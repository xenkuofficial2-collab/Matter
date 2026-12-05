package com.ryn.keyflaw

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Temporary recovery placeholder. Replace with reconstructed application code. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Keyflaw source recovery scaffold — original app code is not yet restored."
            textSize = 18f
            setPadding(32, 32, 32, 32)
        })
    }
}
