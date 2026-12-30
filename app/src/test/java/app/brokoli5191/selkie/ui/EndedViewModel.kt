package app.brokoli5191.selkie.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking

/**
 * Ends a view model as if its page had been closed, and waits until nothing of it runs. Its last
 * coroutines would need the main dispatcher otherwise while the test puts it back, and then either
 * this test fails or the next one.
 */
internal fun ViewModel.end() = runBlocking { viewModelScope.coroutineContext.job.cancelAndJoin() }
