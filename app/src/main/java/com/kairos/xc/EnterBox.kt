package com.kairos.xc

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView

/**
 * Invio nelle caselle di ricerca (1 gennaio 2027, il titolare: «premo invio mi apre il primo risultato, toglilo»): chiude la
 * tastiera e basta, il cursore resta sulla casella; ai risultati si va con la freccia giù. Con la tastiera già chiusa il tasto
 * Invio la riapre (certi telecomandi lo mandano al posto di OK).
 */
class EnterBox(private val box: EditText) : TextView.OnEditorActionListener, TextWatcher {
    /** la tastiera dovrebbe essere aperta */
    var typing = false

    init { box.addTextChangedListener(this); box.setOnEditorActionListener(this) }

    override fun onEditorAction(v: TextView?, action: Int, e: KeyEvent?): Boolean {
        if (e != null && (e.action != KeyEvent.ACTION_DOWN || e.repeatCount > 0)) return true
        val im = box.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return true
        if (e != null && !typing) { typing = true; im.showSoftInput(box, 0) }
        else { typing = false; im.hideSoftInputFromWindow(box.windowToken, 0) }
        return true // «false» farebbe spostare il cursore ad Android
    }

    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun afterTextChanged(s: Editable?) { typing = true }
}
