# MobileAI — Оптимизация и запуск нейросетей на Android

Исследовательское Android-приложение и ML-конвейер для сравнения «сырых» (`FP32`) и оптимизированных (`FP16`, `INT8`, `INT8-DRQ`) нейросетевых классификаторов ImageNet-1k на мобильных процессорах с использованием **LiteRT (TensorFlow Lite)** и **ONNX**.

> **Готовый APK** не хранится в git-дереве и не содержит внутри 1.9 ГБ моделей — его размер всего ~51 МБ. Нужные модели и квантизации скачиваются прямо из приложения в 1 нажатие из репозитория [`viuuga/cnn-test`](https://huggingface.co/viuuga/cnn-test/tree/main).

---

## Скачать приложение (APK)

[![Download APK](https://img.shields.io/badge/Скачать_APK-GitHub_Releases-0F294A?style=for-the-badge&logo=android)](https://github.com/viuuga/REPO/releases/latest/download/app-debug.apk)

> **Примечание для владельца репозитория:** замените `REPO` в ссылке выше на имя вашего GitHub-репозитория и прикрепите файл `app-debug.apk` к релизу (**Releases → Create a new release**). Ссылка `releases/latest/download/app-debug.apk` всегда будет автоматически скачивать самую свежую версию APK.

---

## Основные возможности

- **11 семейств моделей × 4 точности (`FP32`, `FP16`, `INT8`, `INT8-DRQ`):**
  - Классические и мобильные: `MobileNetV3-Small`, `MobileNetV3-Large`, `MobileNetV2`, `ResNet50V2`
  - Сверхтяжёлая современная архитектура: `ConvNeXt V2-Large` (~198M параметров, адаптирована под `TFLITE_BUILTINS` и GPU-делегат)
  - Современные модели 2024 года: `MobileNetV4-Small`, `MobileNetV4-Medium`, `StarNet-S1`, `StarNet-S2`, `StarNet-S3`, `StarNet-S4`
- **Модульная загрузка моделей по требованию:**
  - Нескачанные модели и варианты квантизации подсвечиваются на карточках;
  - Короткое нажатие на нескачанную кнопку — диалог загрузки с прогресс-баром с Hugging Face;
  - Короткое нажатие на скачанную — запуск классификации на камере;
  - Длинное нажатие на скачанную — удаление файла или переход к дообучению.
- **Камера, фото и живой режим:**
  - Видоискатель CameraX, выбор фото из галереи, 3-секундное скользящее усреднение вероятностей в видеорежиме, офлайн-словарь русских названий классов.
- **Локальное дообучение на устройстве (On-Device Training):**
  - Сбор собственных датасетов, добавление русских меток и дообучение головы классификатора для `MobileNetV2/V3` и `ResNet50V2`.
- **Лаборатория честного бенчмарка:**
  - Замер чистого инференса на синтетическом тензоре (`load_ms`, `p50`, `p95`, `mean`, `FPS`, температура батареи), CPU (1/2/4/8 потоков), GPU и NPU без скрытого отката, с экспортом в CSV.

---

## Структура проекта

```text
mobileAi/
├── mobileApp/                  # Android-проект (Kotlin, Jetpack Compose, Material 3, CameraX, LiteRT 2.4.1)
│   ├── app/src/main/java/      # Исходный код приложения
│   └── device-results/         # CSV-замеры с реальных устройств
├── cnnModels/
│   ├── models/                 # Сконвертированные .tflite-файлы (вне Git, на Hugging Face: viuuga/cnn-test)
│   └── pipelines/              # Python-скрипты экспорта и квантизации (Keras/PyTorch → ONNX → TFLite)
└── README.md
```

---

## Сборка из исходников

### Требования
- Android Studio / JDK 17+
- Android SDK (compileSdk 37, minSdk 26 / Android 8.0)

### Сборка APK
```bash
cd mobileApp
./gradlew assembleDebug testDebugUnitTest
```
Готовый APK появится в `mobileApp/app/build/outputs/apk/debug/app-debug.apk`.

### Конвертация моделей (опционально)
```bash
cd cnnModels/pipelines
.venv/bin/python convert_models.py
.venv/bin/python convert_modern_models.py
```

---

## Лицензии

- **Код приложения и скрипты конвейера:** рекомендуется **Apache License 2.0** (или MIT).
- **Веса моделей (`MobileNetV2/V3/V4`, `ResNet50V2`, `StarNet-S1..S4`):** **Apache License 2.0**.
- **Веса `ConvNeXt V2-Large`:** **CC-BY-NC 4.0** (Meta AI — *только для некоммерческого и исследовательского использования*).
