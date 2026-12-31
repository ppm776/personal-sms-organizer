package com.personalsmsorganizer.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.personalsmsorganizer.ui.theme.PersonalSmsOrganizerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PersonalSmsOrganizerTheme {
                OrganizerApp()
            }
        }
    }
}
