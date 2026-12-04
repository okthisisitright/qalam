package com.qalam.privatejournal

import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.*
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import org.json.JSONArray
import org.json.JSONObject

private data class Document(val text: String, val formatting: String)

/** Plain Unicode text remains separately indexed. Versioned formatting ranges use Android-native spans. */
private object DocumentFormat {
    private fun kind(span: Any): String? = when(span) {
        is StyleSpan -> when(span.style) { Typeface.BOLD -> "bold"; Typeface.ITALIC -> "italic"; Typeface.BOLD_ITALIC -> "boldItalic"; else -> null }
        is UnderlineSpan -> "underline"
        is StrikethroughSpan -> "strike"
        is RelativeSizeSpan -> "heading"
        is QuoteSpan -> "quote"
        else -> null
    }
    fun newSpan(kind: String): Any? = when(kind) {
        "bold" -> StyleSpan(Typeface.BOLD)
        "italic" -> StyleSpan(Typeface.ITALIC)
        "boldItalic" -> StyleSpan(Typeface.BOLD_ITALIC)
        "underline" -> UnderlineSpan()
        "strike" -> StrikethroughSpan()
        "heading" -> RelativeSizeSpan(1.45f)
        "quote" -> QuoteSpan(0xff759184.toInt())
        else -> null
    }
    fun capture(text: Editable): Document {
        val ranges = JSONArray()
        text.getSpans(0, text.length, Any::class.java).mapNotNull { span ->
            kind(span)?.let { Triple(it, text.getSpanStart(span), text.getSpanEnd(span)) }
        }.filter { it.second >= 0 && it.third > it.second }.sortedWith(compareBy({ it.second }, { it.third }, { it.first }))
            .forEach { (type,start,end) -> ranges.put(JSONObject().put("type",type).put("start",start).put("end",end)) }
        return Document(text.toString(), JSONObject().put("version",1).put("ranges",ranges).toString())
    }
    fun restore(document: Document): SpannableStringBuilder {
        val output = SpannableStringBuilder(document.text)
        if(document.formatting.isBlank()) return output
        runCatching {
            val record = JSONObject(document.formatting)
            require(record.optInt("version") == 1)
            val ranges = record.getJSONArray("ranges")
            require(ranges.length() <= 50_000)
            for(i in 0 until ranges.length()) {
                val r = ranges.getJSONObject(i)
                val start = r.getInt("start"); val end = r.getInt("end")
                require(start >= 0 && end > start && end <= output.length)
                newSpan(r.getString("type"))?.let { output.setSpan(it,start,end,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
            }
        }
        return output
    }
    fun toggle(editable: Editable, type: String, start: Int, end: Int) {
        if(start < 0 || end <= start || end > editable.length) return
        val intersecting = editable.getSpans(start,end,Any::class.java).filter { kind(it)==type && editable.getSpanStart(it)<end && editable.getSpanEnd(it)>start }
        if(intersecting.isEmpty()) newSpan(type)?.let { editable.setSpan(it,start,end,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
        else intersecting.forEach { span ->
            val a=editable.getSpanStart(span); val b=editable.getSpanEnd(span); editable.removeSpan(span)
            if(a<start) newSpan(type)?.let { editable.setSpan(it,a,start,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
            if(b>end) newSpan(type)?.let { editable.setSpan(it,end,b,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
    }
}

@Composable
fun RichEditor(entry: Entry, ink: Color, muted: Color, accent: Color, focus: Boolean, modifier: Modifier = Modifier,
    options: VaultOptions = VaultOptions(), update: (String,String)->Unit) {
    val latestUpdate by rememberUpdatedState(update)
    var editor by remember(entry.id) { mutableStateOf<EditText?>(null) }
    val history = remember(entry.id) { ArrayDeque<Document>() }
    val redo = remember(entry.id) { ArrayDeque<Document>() }
    var previous by remember(entry.id) { mutableStateOf(Document(entry.body,entry.document)) }
    var applying by remember(entry.id) { mutableStateOf(false) }
    fun publish(e: Editable) {
        if(applying) return
        val next = DocumentFormat.capture(e)
        if(next == previous) return
        if(history.size >= 60) history.removeFirst()
        history.addLast(previous); redo.clear(); previous=next
        latestUpdate(next.text,next.formatting)
    }
    fun restore(doc: Document) {
        val view=editor ?: return
        applying=true
        val position=view.selectionStart.coerceAtLeast(0)
        view.setText(DocumentFormat.restore(doc)); view.setSelection(position.coerceAtMost(view.text.length))
        previous=doc; applying=false; latestUpdate(doc.text,doc.formatting)
    }
    fun runFormat(kind: String) {
        val view=editor ?: return; val e=view.text
        val a=minOf(view.selectionStart,view.selectionEnd).coerceAtLeast(0);val b=maxOf(view.selectionStart,view.selectionEnd).coerceAtLeast(0)
        val lineStart=e.toString().lastIndexOf('\n',(a-1).coerceAtLeast(-1))+1
        when(kind) {
            "bullet" -> e.insert(lineStart,"• ")
            "number" -> e.insert(lineStart,"1. ")
            "check" -> {
                if(e.toString().startsWith("☐ ",lineStart))e.replace(lineStart,lineStart+2,"☑ ")
                else if(e.toString().startsWith("☑ ",lineStart))e.replace(lineStart,lineStart+2,"☐ ")
                else e.insert(lineStart,"☐ ")
            }
            "divider" -> e.insert(b,"\n────────\n")
            "undo" -> if(history.isNotEmpty()){redo.addLast(previous);restore(history.removeLast())}
            "redo" -> if(redo.isNotEmpty()){history.addLast(previous);restore(redo.removeLast())}
            else -> { DocumentFormat.toggle(e,kind,a,b);publish(e);view.invalidate() }
        }
    }
    Column(modifier.fillMaxWidth()) {
        if(!focus) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                listOf("B" to "bold","I" to "italic","U" to "underline","S" to "strike","H" to "heading","❝" to "quote","• list" to "bullet","1. list" to "number","☐" to "check","―" to "divider","Undo" to "undo","Redo" to "redo").forEach { (label,kind) ->
                    TextButton(onClick={runFormat(kind)},contentPadding=PaddingValues(horizontal=12.dp,vertical=6.dp)) { Text(label,color=accent,fontSize=15.sp) }
                }
            }
            Text("Select a passage to apply text formatting.",color=muted,fontSize=12.sp,modifier=Modifier.padding(bottom=8.dp))
        }
        AndroidView(factory={context ->
            EditText(context).apply {
                background=null;setPadding(0,8,0,8);gravity=Gravity.TOP or Gravity.START
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                textDirection=View.TEXT_DIRECTION_FIRST_STRONG
                typeface = when(options.writingFont) {
                    "literary" -> ResourcesCompat.getFont(context,R.font.literata)
                    "sans" -> ResourcesCompat.getFont(context,R.font.manrope)
                    else -> android.graphics.Typeface.DEFAULT
                }
                textSize=options.writingSize.toFloat();setLineSpacing(0f,options.writingSpacing/100f)
                hint="Let the words come…";setTextColor(ink.toArgb());setHintTextColor(muted.toArgb())
                setText(DocumentFormat.restore(previous))
                addTextChangedListener(object:TextWatcher{
                    override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                    override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
                    override fun afterTextChanged(s:Editable?){s?.let(::publish)}
                });editor=this
            }
        },modifier=Modifier.weight(1f).fillMaxWidth(),update={view->view.setTextColor(ink.toArgb());view.setHintTextColor(muted.toArgb())})
    }
}
