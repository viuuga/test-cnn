# test-cnn

## Download / Скачать

- [app-release.apk (v1.1.0)](https://github.com/viuuga/test-cnn/releases/download/v1.1.0/app-release.apk)

---

## English

**test-cnn** is an Android application designed to simplify testing, benchmarking, and comparing convolutional neural networks (CNNs) directly on mobile devices using **LiteRT (TensorFlow Lite)**.

### Key Technical Features

- **Hierarchical Model Catalog & On-Demand Downloads:**
  - Supports **MobileNet** (V2, V3-Small/Large, V4-Small/Medium), **StarNet** (S1–S4), **ResNet50V2**, **ConvNeXt V2-Large**, and **UniRepLKNet** (A, F, P, N, T, S) trained on ImageNet-1k (`224×224`).
  - Models are not bundled inside the APK — required `.tflite` files are downloaded on demand from a configurable remote repository (Hugging Face by default) and stored locally.
- **Quantization & Compression Variants:**
  - Supports `FP32`, `FP16`, `INT8` (full-integer calibrated), and `INT8-DRQ` (dynamic range quantization).
  - Includes `INT4-KL` (mixed 4-bit + 8-bit weight quantization) for heavy architectures (`ResNet50V2`, `ConvNeXt V2-Large`).
- **Real-Time Camera & Image Inference:**
  - Live camera classification via **CameraX** with temporal prediction smoothing, still-photo capture, and gallery image classification.
  - Displays top predictions, confidence scores, and inference latency/FPS, with quick in-camera switching of model, quantization, accelerator, and CPU threads.
- **Hardware Acceleration:**
  - Selectable **LiteRT** execution backends: **CPU** (with configurable thread count), **GPU**, and **NPU**.
- **On-Device Datasets & Transfer Learning:**
  - Built-in dataset editor to create custom classes and collect samples via camera or gallery.
  - Local on-device Transfer Learning (`OnDeviceTrainer`) with configurable epochs (`1–50`), live loss tracking, and saving trained models as separate personal models.
- **Automated Benchmarking:**
  - Run multi-configuration benchmarks across selected models, quantizations, accelerators, and CPU thread counts, with **CSV export** for analysis.
- **Interface & Settings:**
  - English and Russian UI localization, System / Light / Dark theme modes, custom repository URL configuration, and local model storage overview.

---

## Русский

**test-cnn** — Android-приложение для упрощения тестирования, бенчмаркинга и сравнения свёрточных нейронных сетей (CNN) непосредственно на мобильных устройствах с использованием **LiteRT (TensorFlow Lite)**.

### Основные технические возможности

- **Иерархический каталог моделей и загрузка по требованию:**
  - Поддерживаются семейства **MobileNet** (V2, V3-Small/Large, V4-Small/Medium), **StarNet** (S1–S4), **ResNet50V2**, **ConvNeXt V2-Large** и **UniRepLKNet** (A, F, P, N, T, S), обученные на ImageNet-1k (`224×224`).
  - Веса не вшиты в APK — нужные `.tflite`-файлы скачиваются по требованию из настраиваемого удалённого репозитория (по умолчанию Hugging Face) и хранятся локально.
- **Варианты квантизации и сжатия:**
  - Поддерживаются `FP32`, `FP16`, `INT8` (full-integer с калибровкой) и `INT8-DRQ` (динамическая квантизация).
  - Для тяжёлых моделей (`ResNet50V2`, `ConvNeXt V2-Large`) доступен вариант `INT4-KL` (смешанная 4-битная + 8-битная квантизация весов).
- **Классификация с камеры и из галереи:**
  - Инференс в реальном времени через **CameraX** со сглаживанием предсказаний по кадрам, съёмка фото и проверка изображений из галереи.
  - Отображение топ-предсказаний, уверенности и времени инференса/FPS с быстрым переключением модели, точности, ускорителя и числа потоков прямо поверх камеры.
- **Аппаратные ускорители:**
  - Переключение бэкендов **LiteRT**: **CPU** (с выбором числа потоков), **GPU** и **NPU**.
- **Локальные датасеты и дообучение на устройстве:**
  - Встроенный редактор датасетов: создание классов и добавление изображений с камеры или из галереи.
  - Локальный Transfer Learning (`OnDeviceTrainer`) с гибким выбором эпох (`1–50`), отслеживанием функции потерь (`Loss`) и сохранением дообученной модели отдельно от базовой.
- **Автоматический бенчмарк:**
  - Пакетное тестирование по выбранным моделям, квантизациям, ускорителям и потокам CPU с **экспортом результатов в CSV**.
- **Интерфейс и настройки:**
  - Переключение языка (**English / Русский**), поддержка системной, светлой и тёмной темы, настройка URL репозитория моделей и статистика локального хранилища.
