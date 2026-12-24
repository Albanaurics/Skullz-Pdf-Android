package com.skullz.pdf

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class SkullzPdfApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
    }
}
