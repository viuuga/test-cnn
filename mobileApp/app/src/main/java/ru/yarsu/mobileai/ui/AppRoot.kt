package ru.yarsu.mobileai.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.PersonalModelRepository
import ru.yarsu.mobileai.vm.ClassifierViewModel
import ru.yarsu.mobileai.vm.DatasetViewModel

/** Разделы навигации приложения. */
enum class AppDestination(val label: String, val labelEn: String, val icon: ImageVector? = null) {
    MODELS("Модели", "Models", Icons.Filled.Memory),
    DATASETS("Датасеты", "Datasets", Icons.Filled.PhotoLibrary),
    TRAINING("Дообучение", "Training", Icons.Filled.Tune),
    BENCHMARK("Бенчмарк", "Benchmark", Icons.Filled.Speed),
    INFO("Инфо", "Info", Icons.Filled.Info),
    SETTINGS("Настройки", "Settings", Icons.Filled.Settings),
    CAMERA("Камера", "Camera", null),
    ;

    @Composable
    fun localizedLabel(): String = tr(label, labelEn)

    companion object {
        val drawerItems: List<AppDestination> = entries.filter { it.icon != null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    isDarkTheme: Boolean = false,
    useSystemTheme: Boolean = true,
    onToggleSystemTheme: (Boolean) -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit = {},
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.MODELS) }
    var editingDatasetId by rememberSaveable { mutableStateOf<String?>(null) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val classifierViewModel: ClassifierViewModel = viewModel()
    val classifierState by classifierViewModel.uiState.collectAsStateWithLifecycle()
    val datasetViewModel: DatasetViewModel = viewModel()
    val personalModelRepository = remember { PersonalModelRepository(context) }
    var personalModels by remember { mutableStateOf(personalModelRepository.list()) }

    fun refreshPersonalModels() {
        personalModels = personalModelRepository.list()
    }

    fun selectOriginalModel(spec: ModelSpec, target: AppDestination) {
        classifierViewModel.useOriginalModel()
        classifierViewModel.setFamily(spec.family)
        classifierViewModel.setPrecision(spec.precision)
        destination = target
    }

    LaunchedEffect(destination) { refreshPersonalModels() }

    BackHandler(enabled = destination == AppDestination.CAMERA) {
        destination = AppDestination.MODELS
    }
    BackHandler(enabled = destination == AppDestination.DATASETS && editingDatasetId != null) {
        editingDatasetId = null
    }

    val isCamera = destination == AppDestination.CAMERA
    val sectionLabel = if (destination == AppDestination.DATASETS && editingDatasetId != null) {
        tr("Редактирование", "Editing")
    } else {
        destination.localizedLabel()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isCamera,
        drawerContent = {
            AppDrawerContent(
                current = destination,
                isDarkTheme = isDarkTheme,
                onSelect = { target ->
                    destination = target
                    if (target == AppDestination.DATASETS) editingDatasetId = null
                    scope.launch { drawerState.close() }
                },
                onClose = { scope.launch { drawerState.close() } },
            )
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                if (!isCamera) {
                    AppTopBar(
                        sectionLabel = sectionLabel,
                        isDarkTheme = isDarkTheme,
                        showThemeToggle = !useSystemTheme,
                        onOpenMenu = { scope.launch { drawerState.open() } },
                        onToggleTheme = onToggleTheme,
                    )
                }
            },
        ) { innerPadding ->
            val contentModifier = if (isCamera) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(innerPadding)
            }
            Box(modifier = contentModifier) {
                when (destination) {
                    AppDestination.MODELS -> ModelSelectionScreen(
                        personalModels = personalModels,
                        onOriginalModelSelected = { selectOriginalModel(it, AppDestination.CAMERA) },
                        onRetrainModel = { selectOriginalModel(it, AppDestination.TRAINING) },
                        onPersonalModelSelected = { model ->
                            classifierViewModel.usePersonalModel(model)
                            destination = AppDestination.CAMERA
                        },
                        onDeletePersonalModel = { model ->
                            personalModelRepository.delete(model.id)
                            refreshPersonalModels()
                            if (classifierState.personalModel?.id == model.id) {
                                classifierViewModel.useOriginalModel()
                            }
                        },
                    )

                    AppDestination.DATASETS -> if (editingDatasetId == null) {
                        DatasetScreen(
                            viewModel = datasetViewModel,
                            onEditDataset = { id ->
                                editingDatasetId = id
                                datasetViewModel.selectDataset(id)
                            },
                        )
                    } else {
                        DatasetEditScreen(
                            viewModel = datasetViewModel,
                            datasetId = editingDatasetId,
                            onOpenDatasets = { editingDatasetId = null },
                        )
                    }

                    AppDestination.TRAINING -> TrainingScreen(
                        currentModel = classifierState.spec,
                        currentPersonalModel = classifierState.personalModel,
                        personalModels = personalModels,
                        onPersonalModelsChanged = ::refreshPersonalModels,
                        onUsePersonalModel = { model ->
                            classifierViewModel.usePersonalModel(model)
                            destination = AppDestination.CAMERA
                        },
                        onDeletePersonalModel = { model ->
                            personalModelRepository.delete(model.id)
                            refreshPersonalModels()
                        },
                    )

                    AppDestination.BENCHMARK -> BenchmarkScreen()
                    AppDestination.INFO -> InfoScreen()
                    AppDestination.SETTINGS -> SettingsScreen(
                        isDarkTheme = isDarkTheme,
                        useSystemTheme = useSystemTheme,
                        onToggleSystemTheme = onToggleSystemTheme,
                        onToggleTheme = onToggleTheme,
                        onSelectLanguage = onSelectLanguage,
                    )
                    AppDestination.CAMERA -> CameraScreen(
                        viewModel = classifierViewModel,
                        isDarkTheme = isDarkTheme,
                        showThemeToggle = !useSystemTheme,
                        onToggleTheme = onToggleTheme,
                        onBack = { destination = AppDestination.MODELS },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppDrawerContent(
    current: AppDestination,
    isDarkTheme: Boolean,
    onSelect: (AppDestination) -> Unit,
    onClose: () -> Unit,
) {
    val selectedBg = if (isDarkTheme) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val selectedFg = if (isDarkTheme) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    ModalDrawerSheet(
        modifier = Modifier.width(288.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "test-cnn",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "LiteRT · On-Device AI",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = tr("Закрыть меню", "Close menu"))
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(12.dp))
        AppDestination.drawerItems.forEach { item ->
            NavigationDrawerItem(
                icon = { item.icon?.let { Icon(it, contentDescription = null) } },
                label = { Text(item.localizedLabel(), style = MaterialTheme.typography.labelLarge) },
                selected = current == item,
                onClick = { onSelect(item) },
                shape = RoundedCornerShape(12.dp),
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = selectedBg,
                    selectedIconColor = selectedFg,
                    selectedTextColor = selectedFg,
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppTopBar(
    sectionLabel: String,
    isDarkTheme: Boolean,
    showThemeToggle: Boolean,
    onOpenMenu: () -> Unit,
    onToggleTheme: () -> Unit,
) {
    Column {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
            ),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "test-cnn",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = sectionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onOpenMenu) {
                    Icon(Icons.Filled.Menu, contentDescription = tr("Открыть меню навигации", "Open navigation menu"))
                }
            },
            actions = {
                if (showThemeToggle) {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = tr("Переключить тему", "Toggle theme"),
                        )
                    }
                }
            },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
