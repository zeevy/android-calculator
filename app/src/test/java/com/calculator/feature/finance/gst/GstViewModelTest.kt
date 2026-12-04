package com.calculator.feature.finance.gst

import com.calculator.testing.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** [GstViewModel] saves the rate only when it is a valid number. */
@OptIn(ExperimentalCoroutinesApi::class)
class GstViewModelTest {
    private val repo = FakeSettingsRepository()
    private lateinit var viewModel: GstViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = GstViewModel(repo)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a valid rate is saved`() {
        viewModel.setRate("12")
        assertEquals("12", repo.snapshot.value.gstRate)
    }

    @Test
    fun `an empty or half typed rate is not saved`() {
        viewModel.setRate("")
        viewModel.setRate("-")
        viewModel.setRate("1x")
        viewModel.setRate("-5")
        assertEquals("18", repo.snapshot.value.gstRate)
    }
}
