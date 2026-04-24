package com.arny.filetransfer

import android.os.Build

actual val platformName: String = "Android ${Build.VERSION.SDK_INT}"
