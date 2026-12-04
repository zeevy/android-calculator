package com.calculator.core.data.di

import javax.inject.Qualifier

/**
 * Marks the process-wide [kotlinx.coroutines.CoroutineScope] for work that
 * must finish even when the screen that started it is closed, such as
 * saving a history entry.
 */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
