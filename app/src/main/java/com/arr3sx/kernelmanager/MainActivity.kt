package com.arr3sx.kernelmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.arr3sx.kernelmanager.data.ThemePrefs
import com.arr3sx.kernelmanager.ui.KernelManagerApp
import com.arr3sx.kernelmanager.ui.theme.Arr3sxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            var themeMode by remember { mutableStateOf(ThemePrefs.load(this)) }

            Arr3sxTheme(themeMode = themeMode) {
                KernelManagerApp(
                    themeMode = themeMode,
                    onThemeModeChange = { mode ->
                        themeMode = mode
                        ThemePrefs.save(this, mode)
                    },
                )
            }
        }
    }
}
