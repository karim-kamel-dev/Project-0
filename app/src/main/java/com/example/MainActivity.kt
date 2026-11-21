package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.studio.AnimaStudioScreen
import com.example.ui.theme.AnimaStudioTheme
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AnimaStudioTheme { AppNavigation() } }
    }
}

@Composable
fun AppNavigation() {
    val studio: StudioViewModel = viewModel(factory = StudioViewModel.provideFactory())
    AnimaStudioScreen(viewModel = studio, onSignOut = {})
}
