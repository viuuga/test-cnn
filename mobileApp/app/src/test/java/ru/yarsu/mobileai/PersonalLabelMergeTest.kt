package ru.yarsu.mobileai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import ru.yarsu.mobileai.ml.OnDeviceTrainer
import ru.yarsu.mobileai.ml.PersonalLabelMerge
import ru.yarsu.mobileai.ml.PersonalTrainingMode

class PersonalLabelMergeTest {

    @Test fun clean_trims_filters_distinct() {
        assertEquals(listOf("кот", "пёс"), PersonalLabelMerge.clean(listOf(" кот ", "", "кот", "пёс", "пёс")))
    }

    @Test fun fresh_uses_only_new_labels() {
        val result = PersonalLabelMerge.merged(
            mode = PersonalTrainingMode.FRESH_CLEAN,
            existing = listOf("кот", "пёс"),
            newLabels = listOf("машина", "дерево", "машина"),
            maxClasses = OnDeviceTrainer.MAX_ON_DEVICE_CLASSES,
        )
        assertEquals(listOf("машина", "дерево"), result)
    }

    @Test fun fineTune_keeps_previous_plus_new() {
        val result = PersonalLabelMerge.merged(
            mode = PersonalTrainingMode.FINE_TUNE_EXISTING,
            existing = listOf("кот", "пёс"),
            newLabels = listOf("машина", "кот", "дерево"),
            maxClasses = OnDeviceTrainer.MAX_ON_DEVICE_CLASSES,
        )
        assertEquals(listOf("кот", "пёс", "машина", "дерево"), result) // прошлые сохранены, дубликаты убраны
    }

    @Test fun fineTune_capacity_checks_total() {
        try {
            PersonalLabelMerge.merged(
                mode = PersonalTrainingMode.FINE_TUNE_EXISTING,
                existing = (1..30).map { "old_$it" },
                newLabels = listOf("new_1", "new_2", "new_3"),
                maxClasses = 32,
            )
            fail("ожидалась ошибка лимита")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("30") && e.message.orEmpty().contains("32"))
        }
    }

    @Test fun fresh_capacity_checks_new_only() {
        val ok = PersonalLabelMerge.merged(
            mode = PersonalTrainingMode.FRESH_CLEAN,
            existing = (1..30).map { "old_$it" },
            newLabels = listOf("a", "b", "c"),
            maxClasses = 32,
        )
        assertEquals(listOf("a", "b", "c"), ok) // FRESH не считает старые
    }

    @Test fun empty_rejected() {
        try {
            PersonalLabelMerge.merged(PersonalTrainingMode.FRESH_CLEAN, listOf("x"), listOf(" "), 32); fail()
        } catch (_: IllegalArgumentException) { }
    }
}
