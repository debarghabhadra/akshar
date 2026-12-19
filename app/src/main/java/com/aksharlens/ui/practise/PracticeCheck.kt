package com.aksharlens.ui.practise

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.aksharlens.core.contracts.Lang
import com.aksharlens.data.progress.PracticeWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The spelling check every practice screen uses before a word reaches the child. Starts with the
 * small everyday list and switches to the full word list once it has loaded.
 */
@Composable
fun rememberPracticeCheck(): State<(String, Lang) -> String?> {
    val context = LocalContext.current.applicationContext
    return produceState(initialValue = PracticeWords.checker(PracticeWords.loaded())) {
        value = PracticeWords.checker(withContext(Dispatchers.IO) { PracticeWords.load(context) })
    }
}
