package ao.julogic.codestudio.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.text.Layout
import android.text.InputType
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatAutoCompleteTextView
import ao.julogic.codestudio.model.syntax.EditorTheme

class LineNumberedEditor @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.autoCompleteTextViewStyle
) : AppCompatAutoCompleteTextView(context, attrs, defStyleAttr) {

    private val lineNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6A737D")
        textSize = 30f
        textAlign = Paint.Align.RIGHT
        typeface = android.graphics.Typeface.MONOSPACE
    }

    private val lineNumberBgPaint = Paint().apply {
        color = Color.parseColor("#0D1117")
    }

    private val dividerPaint = Paint().apply {
        color = Color.parseColor("#30363D")
        strokeWidth = 2f
    }

    private val currentLinePaint = Paint().apply { color = Color.TRANSPARENT }

    /** Realça a linha onde está o cursor (só quando não há selecção). */
    var currentLineEnabled = true

    private var gutterWidth = 0
    private val gutterPadding = 16
    private val rect = Rect()
    private var initialized = false

    init {
        // Force multiline behavior — AutoCompleteTextView normally collapses to single line
        setHorizontallyScrolling(false)
        isSingleLine = false
        maxLines = Int.MAX_VALUE
        setRawInputType(
            InputType.TYPE_CLASS_TEXT
                or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        )
        // Defer first padding update to after attributes have been applied
        post { initialized = true; safeUpdateGutterWidth() }
    }

    override fun onCreateInputConnection(outAttrs: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection? {
        val ic = super.onCreateInputConnection(outAttrs)
        // Strip IME_FLAG_NO_ENTER_ACTION so Enter inserts a newline instead of triggering action
        outAttrs.imeOptions = outAttrs.imeOptions and android.view.inputmethod.EditorInfo.IME_FLAG_NO_ENTER_ACTION.inv()
        outAttrs.inputType = outAttrs.inputType or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        return ic
    }

    /**
     * AutoCompleteTextView's default behaviour, when no Tokenizer is set,
     * replaces the ENTIRE editor content with `convertResultToString(item)`
     * after our OnItemClickListener runs — which wipes the user's code.
     * We handle insertion manually in EditorFragment.onItemClickListener,
     * so make this a no-op.
     */
    override fun replaceText(text: CharSequence?) {
        // Intentionally empty — insertion is performed by the fragment.
    }



    private fun safeUpdateGutterWidth() {
        try {
            val lineCount = (text?.toString()?.count { it == '\n' } ?: 0) + 1
            val digits = lineCount.toString().length.coerceAtLeast(2)
            gutterWidth = (lineNumberPaint.measureText("0".repeat(digits))).toInt() + gutterPadding * 3
            setPadding(
                gutterWidth + gutterPadding,
                paddingTop.coerceAtLeast(12),
                paddingRight.coerceAtLeast(12),
                paddingBottom.coerceAtLeast(12)
            )
        } catch (_: Throwable) {
            // never crash on padding update
        }
    }

    /** Chamado sempre que o cursor muda: (linha, coluna), ambas a começar em 1. */
    var onCursorChanged: ((line: Int, column: Int) -> Unit)? = null

    // Cache do número da linha lógica: evita contar '\n' desde o início a cada desenho/cursor.
    private var textVersion = 0
    private var cacheVersion = -1
    private var cacheOffset = 0
    private var cacheLine = 1

    /** Número (a partir de 1) da linha lógica que contém [offset]; reaproveita a posição anterior. */
    private fun logicalLineAt(txt: CharSequence, offset: Int): Int {
        val target = offset.coerceIn(0, txt.length)
        if (cacheVersion != textVersion || cacheOffset > txt.length) {
            cacheVersion = textVersion
            cacheOffset = 0
            cacheLine = 1
        }
        var pos = cacheOffset
        var line = cacheLine
        if (target >= pos) {
            while (pos < target) {
                if (txt[pos] == '\n') line++
                pos++
            }
        } else {
            while (pos > target) {
                pos--
                if (txt[pos] == '\n') line--
            }
        }
        cacheOffset = pos
        cacheLine = line
        return line
    }

    /** Linha/coluna lógicas (contam '\n', não quebras visuais) da posição do cursor. */
    fun cursorPosition(): Pair<Int, Int> {
        val txt = text ?: return 1 to 1
        val pos = selectionEnd.coerceIn(0, txt.length)
        val line = logicalLineAt(txt, pos)
        var k = pos
        while (k > 0 && txt[k - 1] != '\n') k--
        return line to (pos - k + 1)
    }

    /** Aplica as cores do tema (fundo, texto, gutter, linha actual e selecção). */
    fun applyTheme(theme: EditorTheme) {
        lineNumberPaint.color = theme.gutterForeground
        lineNumberBgPaint.color = theme.gutterBackground
        dividerPaint.color = theme.gutterDivider
        currentLinePaint.color = theme.currentLine
        setBackgroundColor(theme.background)
        setTextColor(theme.foreground)
        highlightColor = theme.selection
        invalidate()
    }

    /** Intervalo de texto actualmente visível (início da 1.ª e fim da última linha visual), ou null. */
    fun visibleOffsets(): Pair<Int, Int>? {
        val l = layout ?: return null
        if (height <= 0 || l.lineCount == 0) return null
        val first = l.getLineForVertical(scrollY)
        val last = l.getLineForVertical(scrollY + height)
        return l.getLineStart(first) to l.getLineEnd(last)
    }

    /** Chamado quando o utilizador faz scroll (para re-aplicar o realce à nova zona visível). */
    var onScrolled: (() -> Unit)? = null

    override fun onScrollChanged(horiz: Int, vert: Int, oldHoriz: Int, oldVert: Int) {
        super.onScrollChanged(horiz, vert, oldHoriz, oldVert)
        onScrolled?.invoke()
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        // Pode ser chamado durante a construção da View, antes de o callback existir.
        val callback = onCursorChanged ?: return
        try {
            val (line, column) = cursorPosition()
            callback(line, column)
        } catch (_: Throwable) {
            // nunca deixar a barra de estado derrubar o editor
        }
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        textVersion++
        if (initialized) safeUpdateGutterWidth()
    }

    private fun drawCurrentLine(canvas: Canvas, l: Layout, txt: CharSequence) {
        val pos = selectionStart.coerceIn(0, txt.length)
        val visual = l.getLineForOffset(pos)
        var first = visual
        while (first > 0 && txt[l.getLineStart(first) - 1] != '\n') first--
        var last = visual
        while (last < l.lineCount - 1 && txt[l.getLineStart(last + 1) - 1] != '\n') last++
        getLineBounds(first, rect)
        val top = rect.top
        getLineBounds(last, rect)
        val bottom = rect.bottom
        canvas.drawRect(
            scrollX.toFloat() + gutterWidth + 2f,
            top.toFloat(),
            scrollX.toFloat() + width,
            bottom.toFloat(),
            currentLinePaint
        )
    }

    override fun onDraw(canvas: Canvas) {
        try {
            val l = layout
            val txt = text
            lineNumberPaint.textSize = textSize * 0.85f

            // Fundo do gutter e divisória
            canvas.drawRect(
                scrollX.toFloat(), scrollY.toFloat(),
                scrollX.toFloat() + gutterWidth, (scrollY + height).toFloat(),
                lineNumberBgPaint
            )
            canvas.drawLine(
                scrollX.toFloat() + gutterWidth, scrollY.toFloat(),
                scrollX.toFloat() + gutterWidth, (scrollY + height).toFloat(),
                dividerPaint
            )

            if (l != null && txt != null && l.lineCount > 0) {
                if (currentLineEnabled && selectionStart == selectionEnd) drawCurrentLine(canvas, l, txt)

                // Só as linhas visíveis; só a 1.ª linha visual de cada linha lógica leva número
                val firstVisible = l.getLineForVertical(scrollY)
                val lastVisible = minOf(l.getLineForVertical(scrollY + height), l.lineCount - 1)
                var logical = logicalLineAt(txt, l.getLineStart(firstVisible))
                for (i in firstVisible..lastVisible) {
                    val start = l.getLineStart(i)
                    val startsLogicalLine = start == 0 || txt[start - 1] == '\n'
                    if (i > firstVisible && startsLogicalLine) logical++
                    if (startsLogicalLine) {
                        val baseline = getLineBounds(i, rect)
                        canvas.drawText(
                            logical.toString(),
                            scrollX.toFloat() + gutterWidth - gutterPadding,
                            baseline.toFloat(),
                            lineNumberPaint
                        )
                    }
                }
            }

            super.onDraw(canvas)
        } catch (_: Throwable) {
            // protect editor from any draw exception (e.g., transient text/state)
            try { super.onDraw(canvas) } catch (_: Throwable) {}
        }
    }
}
