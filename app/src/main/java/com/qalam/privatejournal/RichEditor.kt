package com.qalam.privatejournal

import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.InputFilter
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.*
import android.view.Gravity
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import org.json.JSONArray
import org.json.JSONObject

internal data class Document(val text: String, val formatting: String)
internal data class FormatRange(val kind: String, val start: Int, val end: Int)
internal data class WritingSnapshot(val text: String, val ranges: List<FormatRange>) {
    fun encode(): Document {
        val serialized = JSONArray()
        ranges.sortedWith(compareBy(FormatRange::start, FormatRange::end, FormatRange::kind)).forEach { range ->
            serialized.put(JSONObject().put("type", range.kind).put("start", range.start).put("end", range.end))
        }
        return Document(text, JSONObject().put("version", 1).put("ranges", serialized).toString())
    }

    fun formattedText(): SpannableStringBuilder = SpannableStringBuilder(text).apply {
        ranges.forEach { range ->
            DocumentFormat.newSpan(range.kind)?.let { setSpan(it, range.start, range.end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
    }
}

/** Plain Unicode text remains separately indexed. Versioned formatting ranges use Android-native spans. */
internal object DocumentFormat {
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
    fun snapshot(text: Editable): WritingSnapshot {
        val ranges = buildList {
            for (span in text.getSpans(0, text.length, Any::class.java)) {
                val type = kind(span) ?: continue
                if (text.getSpanFlags(span) and Spannable.SPAN_COMPOSING != 0) continue
                val start = text.getSpanStart(span)
                val end = text.getSpanEnd(span)
                if (start >= 0 && end > start) add(FormatRange(type, start, end))
            }
        }
        return WritingSnapshot(text.toString(), ranges)
    }

    fun capture(text: Editable): Document = snapshot(text).encode()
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
internal fun RichEditor(
    entry: Entry, ink: Color, muted: Color, accent: Color, focus: Boolean,
    modifier: Modifier = Modifier, options: VaultOptions, draft: WritingSnapshot?, hint: String,
    changed: (() -> WritingSnapshot) -> Unit,
) {
    val latestChanged by rememberUpdatedState(changed)
    var editor by remember(entry.id) { mutableStateOf<EditText?>(null) }
    val snapshot = remember(entry.id) { { DocumentFormat.snapshot(requireNotNull(editor).text) } }
    fun runFormat(kind: String) {
        val view=editor ?: return; val e=view.text
        val a=minOf(view.selectionStart,view.selectionEnd).coerceAtLeast(0);val b=maxOf(view.selectionStart,view.selectionEnd).coerceAtLeast(0)
        val lineStart=e.lastIndexOf('\n',a-1)+1
        when(kind) {
            "bullet" -> e.insert(lineStart,"• ")
            "number" -> {
                val prior = if(lineStart>0)e.subSequence(e.lastIndexOf('\n',lineStart-2)+1,lineStart-1).toString() else ""
                val index=Regex("^(\\d{1,5})\\. ").find(prior)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                e.insert(lineStart,"${index+1}. ")
            }
            "check" -> {
                if(e.startsWith("☐ ",lineStart))e.replace(lineStart,lineStart+2,"☑ ")
                else if(e.startsWith("☑ ",lineStart))e.replace(lineStart,lineStart+2,"☐ ")
                else e.insert(lineStart,"☐ ")
            }
            "divider" -> e.insert(b,"\n────────\n")
            "undo" -> view.onTextContextMenuItem(android.R.id.undo)
            "redo" -> view.onTextContextMenuItem(android.R.id.redo)
            else -> if (b > a) {
                DocumentFormat.toggle(e,kind,a,b)
                latestChanged(snapshot)
                view.invalidate()
            }
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (!focus) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                listOf("B" to "bold", "I" to "italic", "U" to "underline").forEach { (label, kind) ->
                    TextButton(onClick = { runFormat(kind) }, modifier = Modifier.semantics {
                        contentDescription = kind.replaceFirstChar(Char::uppercaseChar)
                    }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Text(label, color = accent, fontSize = 16.sp)
                    }
                }
                var optionsOpen by remember { mutableStateOf(false) }
                Box {
                    TextButton({ optionsOpen = true }) { Text("Format", color = accent) }
                    DropdownMenu(optionsOpen, { optionsOpen = false }) {
                        listOf("Strikethrough" to "strike", "Heading" to "heading", "Quote" to "quote",
                            "Bullet list" to "bullet", "Numbered list" to "number", "Checklist" to "check",
                            "Divider" to "divider", "Undo" to "undo", "Redo" to "redo").forEach { (label, kind) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                optionsOpen = false
                                runFormat(kind)
                            })
                        }
                    }
                }
            }
        }
        AndroidView(factory={context ->
            object : EditText(context) {
                override fun onTextContextMenuItem(id:Int):Boolean {
                    if (id==android.R.id.copy || id==android.R.id.cut || id==android.R.id.shareText) return true
                    return super.onTextContextMenuItem(id)
                }
            }.apply {
                background=null;setPadding(0,8,0,8);gravity=Gravity.TOP or Gravity.START
                isSaveEnabled = false
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                customSelectionActionModeCallback = object : ActionMode.Callback {
                    override fun onCreateActionMode(mode: ActionMode, menu: Menu) = true
                    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                        menu.removeItem(android.R.id.copy)
                        menu.removeItem(android.R.id.cut)
                        menu.removeItem(android.R.id.shareText)
                        for (index in menu.size() - 1 downTo 0) {
                            val item = menu.getItem(index)
                            if (item.intent != null) item.isVisible = false
                        }
                        return true
                    }
                    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = item.intent != null
                    override fun onDestroyActionMode(mode: ActionMode) = Unit
                }
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                filters=arrayOf(InputFilter.LengthFilter(maxOf(280_000,entry.body.length)))
                textDirection=View.TEXT_DIRECTION_FIRST_STRONG
                textAlignment=View.TEXT_ALIGNMENT_TEXT_START
                typeface = when(options.writingFont) {
                    "literary" -> ResourcesCompat.getFont(context,R.font.literata)
                    "sans" -> ResourcesCompat.getFont(context,R.font.qalam_sans)
                    else -> android.graphics.Typeface.DEFAULT
                }
                textSize=options.writingSize.toFloat();setLineSpacing(0f,options.writingSpacing/100f)
                setHint(hint)
                setTextColor(ink.toArgb())
                setHintTextColor(muted.toArgb())
                setText(draft?.formattedText() ?: DocumentFormat.restore(Document(entry.body, entry.document)))
                addTextChangedListener(object:TextWatcher{
                    var applying = false
                    var newline = -1
                    override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                    override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){
                        newline=if(!applying && count==1 && before==0 && s?.getOrNull(start)=='\n')start else -1
                    }
                    override fun afterTextChanged(s:Editable?){
                        if(s==null || applying || editor == null)return
                        val breakAt=newline;newline=-1
                        if(breakAt>=0) {
                            val prior=s.subSequence(s.lastIndexOf('\n',breakAt-1)+1,breakAt).toString()
                            val next = when {
                                prior.startsWith("• ") && prior.length>2 -> "• "
                                (prior.startsWith("☐ ") || prior.startsWith("☑ ")) && prior.length>2 -> "☐ "
                                else -> Regex("^(\\d{1,5})\\. .+").find(prior)?.groupValues?.get(1)?.toIntOrNull()?.let{"${it+1}. "}
                            }
                            if(next!=null) {
                                applying=true
                                try { s.insert(breakAt+1,next); setSelection((breakAt+1+next.length).coerceAtMost(s.length)) }
                                finally { applying=false }
                            }
                        }
                        latestChanged(snapshot)
                    }
                });editor=this
            }
        },modifier=Modifier.weight(1f).fillMaxWidth(),onRelease={view ->
            editor = null
            view.text.clear()
        },update={view ->
            if (view.currentTextColor != ink.toArgb()) view.setTextColor(ink.toArgb())
            if (view.currentHintTextColor != muted.toArgb()) view.setHintTextColor(muted.toArgb())
        })
    }
}
