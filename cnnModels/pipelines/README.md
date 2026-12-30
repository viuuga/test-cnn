# ML pipeline

Конвертация Keras-моделей в TFLite, эталоны для instrumented-тестов и оценка
точности. Приложение использует только TFLite; ONNX — дополнительная ветка для
отчёта.

## Окружение

Проверено на Python 3.14.9, TensorFlow 2.22.0, Keras 3.15.1.

```bash
python3 -m venv .venv
.venv/bin/pip install -r requirements.txt
```

## Данные

```bash
.venv/bin/python prepare_data.py
```

Скрипт скачивает `imagenette2-160.tgz` (~100 МБ) и
`imagenet_class_index.json`, распаковывает датасет в `ml/data/` и генерирует
`app/src/main/assets/labels/imagenet_labels.txt` (1000 строк в порядке индексов
ImageNet/Keras).

ImageNette используется только для калибровки INT8 и проверки точности; в APK
датасет не попадает.

## Конвертация

```bash
.venv/bin/python convert_models.py
```

Что делает скрипт:

1. Создаёт `MobileNetV3Small` и `MobileNetV3Large`
   (`include_preprocessing=False`), `MobileNetV2` и `ResNet50V2` с весами ImageNet.
2. Экспортирует inference-граф через `model.export()` (не
   `tf.saved_model.save()` — иначе INT8-калибровка падает на `READ_VARIABLE`).
3. Конвертирует каждый SavedModel в четыре TFLite-варианта:
   - FP32;
   - FP16 (`supported_types=[float16]`);
   - INT8 full-integer с representative dataset из 200 изображений;
   - INT8 dynamic-range.
4. Проверяет input/output shape и dtype, пишет `out/manifest.json`.
5. Сохраняет эталонный вход и выходы в
   `app/src/androidTest/assets/golden/`.
6. Печатает расхождение каждого варианта с FP32.

Модели кладутся в `app/src/main/assets/models/`. В `app/build.gradle.kts`
включено `noCompress += "tflite"`, чтобы `AssetManager.openFd` работал без
распаковки.

### Почему MobileNetV3 без встроенного препроцессинга

Keras `MobileNetV3Small` и `MobileNetV3Large` по умолчанию содержат `Rescaling`,
который ждёт `0..255`. MobileNetV2 и ResNet50V2 такого встроенного слоя не имеют.
Чтобы все модели принимали одинаковый вход `[-1, 1]`, V3 создаётся с
`include_preprocessing=False`. Приложение подаёт `pixel / 127.5 - 1`.

### Единый препроцессинг

Калибровка, эталонный вход для goldens и оценка точности используют ту же
геометрию, что и приложение: center-crop до квадрата, bilinear resize 224×224,
RGB, `[-1, 1]`. Это важно: при простом resize с искажением пропорций метрики на
хосте не соответствуют тому, что видит модель на телефоне.

### Проверка интерпретатором

`tf.lite.Interpreter` в Python запускается с
`BUILTIN_WITHOUT_DEFAULT_DELEGATES`: дефолтный XNNPACK не готовит некоторые
INT8-графы (`failed to prepare`). На Android используется LiteRT, поэтому это
ограничение не переносится на приложение автоматически.

## Оценка точности

```bash
.venv/bin/python evaluate.py --limit 500
```

Результаты:

- `out/evaluation.json` — числа;
- `out/evaluation.md` — таблица.

Top-1 считается по 10 классам ImageNette (не по полному ImageNet), а
«совпадение» — с предсказанием FP32 на том же изображении. Смотрите
[../README.md](../README.md) и [../REPORT.md](../REPORT.md).

## ONNX (опционально)

```bash
.venv/bin/python export_onnx.py
```

Использует `tf2onnx` (opset 18) и складывает модели в `out/onnx/`. Если установлен
`onnxruntime`, скрипт сверяет выход ONNX с TFLite FP32 на эталонном входе.
ONNX не входит в APK.

## Типичные проблемы

| Симптом | Причина / решение |
|---|---|
| `READ_VARIABLE` при INT8 | использован `tf.saved_model.save`; нужен `model.export()` |
| INT8 не запускается в Python | XNNPACK не готовит граф; используйте `BUILTIN_WITHOUT_DEFAULT_DELEGATES` |
| Низкая уверенность MobileNetV3 | не отключён встроенный `Rescaling`; нужен `include_preprocessing=False` |
| Мало изображений для калибровки | не распакован ImageNette; запустите `prepare_data.py` |

## Онлайн-дообучение (LiteRT on-device, `*_on_device.tflite`)

```bash
.venv/bin/python make_on_device_training_model.py --all
```

Создаёт `mobilenet_*_on_device.tflite` / `resnet50_v2_on_device.tflite`
(сигнатуры `train` / `infer` / `reset` / `export_head` / `restore_head`,
обучается только `personal_head`, `MAX_ON_DEVICE_CLASSES=32`) в
`app/src/main/assets/models/` и `out/on_device_training/`.

**Почему `restore_head.kernel` фиксирован `[featureSize, 32]`.**
Раньше `kernel` объявлялся `[None, 32]`. TFLite фиксировал вход как `[1, 32]`
и вставлял `RESHAPE -> [featureSize, 32]`. Приложение передаёт
`featureSize × 32` элементов, а LiteRT без XNNPACK не подгоняет форму входа
сигнатуры, поэтому `allocateTensors` падал:

```
num_input_elements != num_output_elements (32 != 18432)
Node number 3 (RESHAPE) failed to prepare
```

`featureSize` = 576 (MobileNetV3-Small) / 960 (MobileNetV3-Large) /
1280 (MobileNetV2) / 2048 (ResNet50V2); `18432 = 576×32`. Сейчас `restore_head`
принимает kernel фиксированной формы `[featureSize, 32]`, отдельный `RESHAPE`
не нужен, `kernel.assign(kernel)`. На стороне Android (`PersonalHead`)
проверяется, что `head.bin` содержит `featureSize×32 + 32` float32, и
best-effort подгоняется форма входа сигнатуры. Модели нужно перегенерировать
и пере-дообучить личные модели (`restore_head` меняется).

### Режим обучения: чистая vs дообучение (`PersonalTrainingMode`)

По умолчанию личные модели обучались так, что `labels_ru` **перезаписывался**
только классами нового датасета, `reset`/restore `personal_head` + обучение **только**
на новых фото -> прошлые классы терялись, на новых происходило катастрофическое
забывание. Теперь на экране «Дообучение» выбор:

- **`FRESH_CLEAN` «Обучить чистую модель с нуля»**: `reset()` head; `labels_ru`
  = только классы нового датасета; обучаются только новые; прошлое состояние
  этой модели НЕ сохраняется.
- **`FINE_TUNE_EXISTING` «Дообучить существующую»**: `restore_head` (если `head.bin`
  есть); `labels_ru = existing + new` (trim, фильтр, `distinct`, порядок старых→новые);
  прошлые классы сохраняются, новые добавляются; **лимит `MAX_ON_DEVICE_CLASSES=32`
  считается по ОБЪЕДИНЁННОМУ списку** (`PersonalLabelMerge`).
  - **Replay / rehearsal** (`TrainingViewModel.collectReplay`): примеры **старых**
    классов подмешиваются из других локальных датасетов (не более 8/класс, 128 всего),
    если фото старых классов есть; dataset-local `labelIndex` ремапятся в индекс
    объединённого списка **по имени** класса; one-hot — `MAX_ON_DEVICE_CLASSES`.
  - Если фото прошлых классов в приложении не сохранены, replay пустой:
    классы и head-веса не стираются, но **гарантию «не забыть» без старых данных
    дать нельзя**; обучение только на новых данных может изменить точность прошлых
    классов. Frozen base общая; обучается только `personal_head`.
- Источник модели отдельно (`PersonalFineTuneMode`): `FINE_TUNE_THIS_MODEL`
  (дообучить выбранную личную) / `MAKE_COPY_AND_FINE_TUNE` (копия + дообучение);
  `FRESH_CLEAN` можно применить и к личной, и к новой модели.
