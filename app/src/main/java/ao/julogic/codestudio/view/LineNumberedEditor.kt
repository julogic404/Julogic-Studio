/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ao.julogic.codestudio.view

import kotlin.math.roundToInt
import android.view.ScaleGestureDetector
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.InputType
import android.text.Spanned
import android.text.Editable
import android.text.TextWatcher
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.appcompat.widget.AppCompatAutoCompleteTextView
import ao.julogic.codestudio.model.folding.FoldFinder
import ao.julogic.codestudio.model.folding.FoldMode
import ao.julogic.codestudio.model.folding.FoldRegion
import ao.julogic.codestudio.model.syntax.EditorTheme
import java.util.concurrent.Executors
import kotlin.math.abs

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

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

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
        // A barra de scroll do sistema é substituída pelo "scrubber" desenhado abaixo
        isVerticalScrollBarEnabled = false
        // Quebra de linhas simples e sem hifenização: o layout de ficheiros grandes fica mais leve
        if (Build.VERSION.SDK_INT >= 23) {
            breakStrategy = Layout.BREAK_STRATEGY_SIMPLE
            hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        }
        // Conta as linhas só na zona alterada (em vez de percorrer o ficheiro a cada tecla)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                // Recua a cache de linha para antes da edição, onde o texto não muda
                if (cacheOffset > start) logicalLineAt(s, start)
                totalLines -= newlines(s, start, start + count)
            }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                totalLines += newlines(s, start, start + count)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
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



    /**
     * O AutoCompleteTextView filtraria com o ficheiro INTEIRO (copiado a cada tecla).
     * Basta a palavra que está antes do cursor.
     */
    override fun performFiltering(text: CharSequence?, keyCode: Int) {
        if (text == null) return super.performFiltering(text, keyCode)
        val cursor = selectionEnd.coerceIn(0, text.length)
        var start = cursor
        while (start > 0 && cursor - start < 80 &&
            (text[start - 1].isLetterOrDigit() || text[start - 1] in "-_$.")
        ) start--
        super.performFiltering(text.substring(start, cursor), keyCode)
    }

    /** Volta a filtrar depois de a lista de sugestões mudar. */
    fun refilter() = performFiltering(text, 0)

    private fun safeUpdateGutterWidth() {
        try {
            lineNumberPaint.textSize = textSize * 0.85f
            val digits = totalLines.toString().length.coerceAtLeast(2)
            gutterWidth = (lineNumberPaint.measureText("0".repeat(digits))).toInt() + gutterPadding * 3 + foldColumnPx()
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

    private var totalLines = 1

    private fun newlines(s: CharSequence, from: Int, to: Int): Int {
        var n = 0
        for (i in from until to) if (s[i] == '\n') n++
        return n
    }

    // Cache do número da linha lógica: só anda a distância desde a última posição pedida.
    private var textVersion = 0
    private var cacheOffset = 0
    private var cacheLine = 1

    /** Número (a partir de 1) da linha lógica que contém [offset]. */
    private fun logicalLineAt(txt: CharSequence, offset: Int): Int {
        val target = offset.coerceIn(0, txt.length)
        var pos = cacheOffset
        var line = cacheLine
        if (pos > txt.length || target < pos / 2) {
            pos = 0
            line = 1
        }
        if (target >= pos) {
            line += newlines(txt, pos, target)
        } else {
            line -= newlines(txt, target, pos)
        }
        cacheOffset = target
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
        thumbIdleColor = theme.gutterForeground
        thumbActiveColor = theme.foreground
        bubbleBgColor = theme.gutterBackground
        bubbleTextColor = theme.foreground
        bubbleBorderColor = theme.gutterDivider
        chevronPaint.color = theme.gutterForeground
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
        if (foldReady) showThumb()
        onScrolled?.invoke()
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        // O cursor nunca fica numa linha escondida: entrar numa zona recolhida expande-a
        // O cursor mudou (toque, teclado, setas): o editor volta a segui-lo
        userScrolled = false
        if (foldReady && activeFolds.isNotEmpty() && !foldBusy) unfoldAround(selStart, selEnd)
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
        if (foldReady) {
            userScrolled = false // ao escrever, o editor volta a seguir o cursor
            onFoldTextChanged(start, lengthBefore, lengthAfter)
        }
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
                val foldCol = foldColumnPx()
                val firstVisible = l.getLineForVertical(scrollY)
                val lastVisible = minOf(l.getLineForVertical(scrollY + height), l.lineCount - 1)
                var logical = logicalLineAt(txt, l.getLineStart(firstVisible))
                for (i in firstVisible..lastVisible) {
                    val start = l.getLineStart(i)
                    val startsLogicalLine = start == 0 || txt[start - 1] == '\n'
                    if (i > firstVisible && startsLogicalLine) logical++
                    if (!startsLogicalLine) continue
                    // Linhas recolhidas têm altura 0: não levam número
                    if (l.getLineBottom(i) == l.getLineTop(i)) continue

                    val baseline = getLineBounds(i, rect)
                    canvas.drawText(
                        logical.toString(),
                        scrollX.toFloat() + gutterWidth - gutterPadding - foldCol,
                        baseline.toFloat(),
                        lineNumberPaint
                    )
                    val region = if (foldCol > 0) regionByHeader[start] else null
                    if (region != null) {
                        val folded = foldedActive(region) != null
                        chevronPaint.alpha = if (folded) 255 else 150
                        drawChevron(
                            canvas,
                            scrollX.toFloat() + gutterWidth - foldCol / 2f - 2f,
                            baseline - lineNumberPaint.textSize * 0.32f,
                            lineNumberPaint.textSize * 0.42f,
                            folded
                        )
                    }
                }
            }

            super.onDraw(canvas)

            if (l != null && txt != null) {
                drawFoldChips(canvas, l)
                drawScrubber(canvas, l, txt)
            }
        } catch (_: Throwable) {
            // protect editor from any draw exception (e.g., transient text/state)
            try { super.onDraw(canvas) } catch (_: Throwable) {}
        }
    }

    // =====================================================================================
    // Code folding (recolher/expandir blocos)
    // =====================================================================================

    /** Como achar zonas recolhíveis deste ficheiro (definido pelo fragmento conforme a extensão). */
    var foldMode: FoldMode = FoldMode.NONE
        set(value) {
            if (field == value) return
            unfoldAll()
            field = value
            regions = emptyList()
            regionByHeader.clear()
            if (initialized) safeUpdateGutterWidth()
            scheduleFoldScan(0L)
            invalidate()
        }

    private class ActiveFold(
        val height: FoldHeightSpan,
        val hides: List<FoldHiddenTextSpan>,
        var hs: Int,   // início da 1.ª linha escondida (acompanha as edições)
        var he: Int    // início da linha a seguir à última escondida
    )

    private var regions: List<FoldRegion> = emptyList()
    private val regionByHeader = HashMap<Int, FoldRegion>()
    private val regionByHiddenStart = HashMap<Int, FoldRegion>()
    private val activeFolds = ArrayList<ActiveFold>()
    private var foldBusy = false

    private val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#6A737D") }
    private val chevronPath = Path()
    private val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chipRects = ArrayList<Pair<RectF, FoldRegion>>()

    private fun foldColumnPx(): Int = if (foldMode == FoldMode.NONE) 0 else dp(18f).toInt()

    private fun rebuildHeaderMap() {
        regionByHeader.clear()
        regionByHiddenStart.clear()
        for (r in regions) {
            regionByHeader[r.headerStart] = r
            regionByHiddenStart[r.hiddenStart] = r
        }
    }

    private fun foldedActive(region: FoldRegion): ActiveFold? =
        activeFolds.firstOrNull { it.hs == region.hiddenStart && it.he == region.hiddenEnd }

    fun isFolded(region: FoldRegion): Boolean = foldedActive(region) != null

    /** Recolhe [region]: esconde as linhas (texto invisível + altura 0). O texto não é alterado. */
    fun fold(region: FoldRegion) {
        val e = text ?: return
        if (foldedActive(region) != null) return
        if (region.hiddenStart <= 0 || region.hiddenEnd > e.length || region.hiddenStart >= region.hiddenEnd) return
        foldBusy = true
        try {
            // O cursor não pode ficar numa linha escondida: sobe para o fim do cabeçalho
            if (insideHidden(selectionStart, region.hiddenStart, region.hiddenEnd, e.length) ||
                insideHidden(selectionEnd, region.hiddenStart, region.hiddenEnd, e.length)
            ) {
                setSelection(region.hiddenStart - 1)
            }
            val hides = ArrayList<FoldHiddenTextSpan>()
            var lineStart = region.hiddenStart
            for (i in region.hiddenStart until region.hiddenEnd) {
                if (e[i] == '\n') {
                    if (i > lineStart) hides += addHiddenSpan(e, lineStart, i)
                    lineStart = i + 1
                }
            }
            if (region.hiddenEnd > lineStart) hides += addHiddenSpan(e, lineStart, region.hiddenEnd)
            val height = FoldHeightSpan(this)
            e.setSpan(height, region.hiddenStart, region.hiddenEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            activeFolds += ActiveFold(height, hides, region.hiddenStart, region.hiddenEnd)
        } finally {
            foldBusy = false
        }
        invalidate()
    }

    private fun addHiddenSpan(e: android.text.Editable, start: Int, end: Int): FoldHiddenTextSpan {
        val span = FoldHiddenTextSpan()
        e.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span
    }

    /**
     * Expande uma dobra: tira os spans que escondem as linhas.
     * [deferred] = true quando chamado no meio de uma edição de texto/selecção: mexer em spans
     * nesse momento faria o layout recalcular com o texto a meio da alteração, por isso a remoção
     * dos spans fica para logo a seguir (o registo interno actualiza-se já).
     */
    private fun unfoldActive(a: ActiveFold, deferred: Boolean = false) {
        activeFolds.remove(a)
        val e = text ?: return
        val remove = Runnable {
            foldBusy = true
            try {
                e.removeSpan(a.height)
                for (h in a.hides) e.removeSpan(h)
            } finally {
                foldBusy = false
            }
            invalidate()
        }
        if (deferred) post(remove) else remove.run()
    }

    fun unfold(region: FoldRegion) {
        foldedActive(region)?.let { unfoldActive(it) }
    }

    fun toggleFold(region: FoldRegion) {
        if (foldedActive(region) != null) unfold(region) else fold(region)
    }

    fun unfoldAll() {
        for (a in activeFolds.toList()) unfoldActive(a)
    }

    private fun insideHidden(offset: Int, hs: Int, he: Int, length: Int): Boolean =
        (offset >= hs && offset < he) || (he >= length && offset == length && hs < length)

    /** Expande as zonas recolhidas que contenham a selecção. */
    private fun unfoldAround(selStart: Int, selEnd: Int) {
        val len = text?.length ?: return
        for (a in activeFolds.toList()) {
            if (insideHidden(selStart, a.hs, a.he, len) || insideHidden(selEnd, a.hs, a.he, len)) {
                unfoldActive(a, deferred = true)
            }
        }
    }

    /** Expande o que esconder a posição [offset] (ex.: ir para uma linha com erro). */
    fun revealOffset(offset: Int) {
        val len = text?.length ?: return
        for (a in activeFolds.toList()) if (insideHidden(offset, a.hs, a.he, len)) unfoldActive(a)
    }

    /**
     * Uma edição mudou o texto: desfaz as dobras que ela toca e desloca as outras.
     * Chamado depois da alteração; os offsets de [regions] e [activeFolds] ainda são os de antes.
     */
    private fun onFoldTextChanged(start: Int, before: Int, after: Int) {
        if (foldMode == FoldMode.NONE) return
        val delta = after - before
        val editEnd = start + before

        fun touches(hs: Int, he: Int): Boolean =
            if (before == 0) start >= hs && start < he            // inserir dentro da zona escondida
            else start < he && editEnd > hs - 1                    // apagar/substituir (inclui o '\n' do cabeçalho)

        fun shift(off: Int): Int = when {
            off <= start -> off
            off >= editEnd -> off + delta
            else -> -1
        }

        for (a in activeFolds.toList()) {
            val ns = shift(a.hs)
            val ne = shift(a.he)
            if (touches(a.hs, a.he) || ns < 0 || ne < 0) {
                unfoldActive(a, deferred = true)
            } else {
                a.hs = ns
                a.he = ne
            }
        }
        if (regions.isNotEmpty()) {
            val shifted = ArrayList<FoldRegion>(regions.size)
            for (r in regions) {
                if (touches(r.hiddenStart, r.hiddenEnd)) continue
                val hd = shift(r.headerStart)
                val hs = shift(r.hiddenStart)
                val he = shift(r.hiddenEnd)
                if (hd < 0 || hs < 0 || he < 0) continue
                shifted += r.copy(headerStart = hd, hiddenStart = hs, hiddenEnd = he)
            }
            regions = shifted
            rebuildHeaderMap()
        }
        scheduleFoldScan(350L)
    }

    // ---- procura das zonas (em segundo plano, com atraso para não pesar enquanto se escreve)

    private val foldScanRunnable = Runnable { startFoldScan() }

    private fun scheduleFoldScan(delayMs: Long) {
        removeCallbacks(foldScanRunnable)
        if (foldMode != FoldMode.NONE) postDelayed(foldScanRunnable, delayMs)
    }

    private fun startFoldScan() {
        val mode = foldMode
        val e = text ?: return
        if (mode == FoldMode.NONE || e.length > FOLD_MAX_CHARS) return
        val snapshot = e.toString()
        val version = textVersion
        foldExecutor.execute {
            val found = try { FoldFinder.find(snapshot, mode) } catch (_: Throwable) { emptyList() }
            post {
                if (version == textVersion && mode == foldMode) applyFoldScan(found)
            }
        }
    }

    private fun applyFoldScan(found: List<FoldRegion>) {
        // Dobras cuja zona deixou de existir expandem-se
        for (a in activeFolds.toList()) {
            if (found.none { it.hiddenStart == a.hs && it.hiddenEnd == a.he }) unfoldActive(a)
        }
        regions = found
        rebuildHeaderMap()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        if (foldReady) {
            removeCallbacks(foldScanRunnable)
            removeCallbacks(thumbHideRunnable)
            removeCallbacks(clampScrollRunnable)
            thumbFade?.cancel()
        }
        super.onDetachedFromWindow()
    }

    // ---- desenho: chevron no gutter e "…" ao fim do cabeçalho

    private fun drawChevron(canvas: Canvas, cx: Float, cy: Float, size: Float, folded: Boolean) {
        chevronPath.reset()
        if (folded) { // ▸
            chevronPath.moveTo(cx - size * 0.45f, cy - size * 0.65f)
            chevronPath.lineTo(cx + size * 0.55f, cy)
            chevronPath.lineTo(cx - size * 0.45f, cy + size * 0.65f)
        } else {      // ▾
            chevronPath.moveTo(cx - size * 0.65f, cy - size * 0.4f)
            chevronPath.lineTo(cx + size * 0.65f, cy - size * 0.4f)
            chevronPath.lineTo(cx, cy + size * 0.55f)
        }
        chevronPath.close()
        canvas.drawPath(chevronPath, chevronPaint)
    }

    /** Pastilha "···" ao fim da linha de cabeçalho das zonas recolhidas visíveis. */
    private fun drawFoldChips(canvas: Canvas, l: Layout) {
        chipRects.clear()
        if (activeFolds.isEmpty()) return
        val firstVisibleOffset = l.getLineStart(l.getLineForVertical(scrollY))
        val lastVisibleOffset = l.getLineEnd(minOf(l.getLineForVertical(scrollY + height), l.lineCount - 1))
        for (a in activeFolds) {
            val headerEnd = a.hs - 1
            if (headerEnd < firstVisibleOffset || headerEnd > lastVisibleOffset) continue
            val region = regionByHiddenStart[a.hs]?.takeIf { it.hiddenEnd == a.he } ?: continue
            val line = l.getLineForOffset(headerEnd)
            val baseline = getLineBounds(line, rect)
            val x0 = compoundPaddingLeft + l.getLineRight(line) + dp(8f)
            val h = lineNumberPaint.textSize * 0.95f
            val w = dp(30f)
            val cy = baseline - lineNumberPaint.textSize * 0.32f
            val box = RectF(x0, cy - h / 2f, x0 + w, cy + h / 2f)
            chipPaint.style = Paint.Style.FILL
            chipPaint.color = thumbIdleColor
            chipPaint.alpha = 55
            canvas.drawRoundRect(box, dp(5f), dp(5f), chipPaint)
            chipPaint.alpha = 220
            val dot = dp(1.6f)
            for (k in -1..1) canvas.drawCircle(box.centerX() + k * dp(6f), box.centerY(), dot, chipPaint)
            chipRects += box to region
        }
    }

    /** Região de dobra sob o toque (chevron no gutter ou pastilha), se houver. */
    private fun foldHit(x: Float, y: Float): FoldRegion? {
        val l = layout ?: return null
        val cx = x + scrollX
        val cy = y + scrollY
        for ((box, r) in chipRects) {
            if (cx >= box.left - dp(6f) && cx <= box.right + dp(6f) && cy >= box.top - dp(6f) && cy <= box.bottom + dp(6f)) return r
        }
        val foldCol = foldColumnPx()
        if (foldCol > 0 && x >= gutterWidth - foldCol - dp(8f) && x <= gutterWidth + dp(4f)) {
            val line = l.getLineForVertical(cy.toInt())
            val start = l.getLineStart(line)
            val txt = text ?: return null
            if ((start == 0 || txt[start - 1] == '\n') && l.getLineBottom(line) != l.getLineTop(line)) {
                return regionByHeader[start]
            }
        }
        return null
    }

    // =====================================================================================
    // Scrollbar scrubbing (arrastar a barra de scroll para navegar depressa)
    // =====================================================================================

    private var thumbIdleColor = Color.parseColor("#6A737D")
    private var thumbActiveColor = Color.parseColor("#C9D1D9")
    private var bubbleBgColor = Color.parseColor("#161B22")
    private var bubbleTextColor = Color.parseColor("#C9D1D9")
    private var bubbleBorderColor = Color.parseColor("#30363D")

    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }

    // true depois de o utilizador navegar (dedo ou polegar). O TextView volta a mostrar o cursor
    // em quase qualquer relayout (ex.: o teclado abre ao largar o dedo); enquanto isto estiver
    // activo ignoramos esse pedido e o texto fica onde foi deixado.
    private var userScrolled = false

    private var touchDownScrollY = 0
    private var touchDownSelStart = 0
    private var touchDownSelEnd = 0

    override fun bringPointIntoView(offset: Int): Boolean =
        if (userScrolled) false else super.bringPointIntoView(offset)

    /** O toque actual está a fazer scroll (e não a seleccionar texto). */
    private fun isScrollGesture(): Boolean =
        scrollY != touchDownScrollY &&
            selectionStart == touchDownSelStart && selectionEnd == touchDownSelEnd

    /** Depois de o editor mudar de tamanho não pode sobrar espaço vazio por baixo do texto. */
    private val clampScrollRunnable = Runnable {
        val max = (computeVerticalScrollRange() - computeVerticalScrollExtent()).coerceAtLeast(0)
        if (scrollY > max) scrollTo(scrollX, max)
    }

    private var thumbAlpha = 0f
    private var thumbDragging = false
    private var thumbGrabOffset = 0f
    private var thumbFade: ValueAnimator? = null
    private val thumbHideRunnable = Runnable { fadeThumbOut() }
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private fun thumbTrackTop() = dp(8f)
    private fun thumbTrackBottom() = height - dp(8f)

    /** Aparece ao fazer scroll e some ~1,2 s depois de parar. */
    private fun showThumb() {
        if (computeVerticalScrollRange() <= computeVerticalScrollExtent() + 1) return
        thumbFade?.cancel()
        thumbAlpha = 1f
        removeCallbacks(thumbHideRunnable)
        if (!thumbDragging) postDelayed(thumbHideRunnable, 1200L)
        invalidate()
    }

    private fun fadeThumbOut() {
        if (thumbDragging) return
        thumbFade?.cancel()
        thumbFade = ValueAnimator.ofFloat(thumbAlpha, 0f).apply {
            duration = 250L
            addUpdateListener { thumbAlpha = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    /** Altura e posição (em coordenadas da view) do polegar, ou null se não há o que rolar. */
    private fun thumbGeometry(): Pair<Float, Float>? {
        val range = computeVerticalScrollRange()
        val extent = computeVerticalScrollExtent()
        if (range <= extent + 1 || height <= 0) return null
        val trackTop = thumbTrackTop()
        val track = thumbTrackBottom() - trackTop
        val thumbH = maxOf(dp(44f), track * extent / range).coerceAtMost(track)
        val maxScroll = (range - extent).toFloat()
        val top = trackTop + (scrollY.coerceIn(0, maxScroll.toInt()) / maxScroll) * (track - thumbH)
        return top to thumbH
    }

    private fun drawScrubber(canvas: Canvas, l: Layout, txt: CharSequence) {
        if (thumbAlpha <= 0.01f && !thumbDragging) return
        val (top, thumbH) = thumbGeometry() ?: return
        val w = if (thumbDragging) dp(8f) else dp(5f)
        val right = scrollX + width - dp(3f)
        val rectF = RectF(right - w, scrollY + top, right, scrollY + top + thumbH)
        thumbPaint.color = if (thumbDragging) thumbActiveColor else thumbIdleColor
        thumbPaint.alpha = if (thumbDragging) 230 else (200 * thumbAlpha).toInt()
        canvas.drawRoundRect(rectF, w / 2f, w / 2f, thumbPaint)

        if (thumbDragging) {
            // Balão "Linha N / M" ao lado do polegar
            val firstLine = l.getLineForVertical(scrollY)
            val current = logicalLineAt(txt, l.getLineStart(firstLine))
            val label = "$current / $totalLines"
            bubbleTextPaint.textSize = textSize * 0.9f
            bubbleTextPaint.color = bubbleTextColor
            val padH = dp(10f)
            val padV = dp(6f)
            val bw = bubbleTextPaint.measureText(label) + padH * 2
            val bh = bubbleTextPaint.textSize + padV * 2
            val bRight = rectF.left - dp(10f)
            val cy = (scrollY + top + thumbH / 2f).coerceIn(scrollY + bh / 2f + dp(4f), scrollY + height - bh / 2f - dp(4f))
            val bubble = RectF(bRight - bw, cy - bh / 2f, bRight, cy + bh / 2f)
            bubblePaint.style = Paint.Style.FILL
            bubblePaint.color = bubbleBgColor
            canvas.drawRoundRect(bubble, dp(8f), dp(8f), bubblePaint)
            bubblePaint.style = Paint.Style.STROKE
            bubblePaint.strokeWidth = dp(1f)
            bubblePaint.color = bubbleBorderColor
            canvas.drawRoundRect(bubble, dp(8f), dp(8f), bubblePaint)
            canvas.drawText(label, bubble.centerX(), bubble.centerY() + bubbleTextPaint.textSize * 0.35f, bubbleTextPaint)
        }
    }

    private var foldDown: FoldRegion? = null
    private var foldDownX = 0f
    private var foldDownY = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (foldReady && userScrolled) post(clampScrollRunnable)
    }

    // ---- pinça (dois dedos) para aumentar/diminuir a letra

    /** Chamado quando a pinça muda o tamanho da letra (em sp). */
    var onFontSizeChanged: ((sp: Int) -> Unit)? = null

    private var pinching = false
    private var pinchSize = 0f

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            pinchSize = textSize / resources.displayMetrics.scaledDensity
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            pinchSize = (pinchSize * detector.scaleFactor).coerceIn(MIN_FONT_SP.toFloat(), MAX_FONT_SP.toFloat())
            applyFontSize(pinchSize.roundToInt(), detector.focusY)
            return true
        }
    }).apply {
        // Sem isto, um toque duplo seguido de arrasto também mudaria o tamanho
        isQuickScaleEnabled = false
    }

    /** Muda o tamanho mantendo debaixo dos dedos a mesma linha do texto. */
    private fun applyFontSize(sp: Int, focusY: Float) {
        if (sp == (textSize / resources.displayMetrics.scaledDensity).roundToInt()) return
        val before = layout ?: return
        val offset = before.getLineStart(before.getLineForVertical((scrollY + focusY).toInt()))
        userScrolled = true
        textSize = sp.toFloat()
        onFontSizeChanged?.invoke(sp)
        post {
            val after = layout ?: return@post
            val top = after.getLineTop(after.getLineForOffset(offset.coerceAtMost(length())))
            val max = (computeVerticalScrollRange() - computeVerticalScrollExtent()).coerceAtLeast(0)
            scrollTo(scrollX, (top - focusY.toInt()).coerceIn(0, max))
        }
    }

    override fun setTextSize(unit: Int, size: Float) {
        super.setTextSize(unit, size)
        // A largura da margem dos números acompanha a letra
        if (foldReady && initialized) safeUpdateGutterWidth()
    }

    /** true enquanto o gesto for de dois dedos: não move o cursor, não selecciona nem faz scroll. */
    private fun handlePinch(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) pinching = false
        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && !pinching) {
            pinching = true
            foldDown = null
            thumbDragging = false
            parent?.requestDisallowInterceptTouchEvent(true)
            val cancel = MotionEvent.obtain(event)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.onTouchEvent(cancel)
            cancel.recycle()
        }
        if (!pinching) return false
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            pinching = false
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (handlePinch(event)) return true
        // 1) arrastar o polegar da barra de scroll
        if (handleScrub(event)) return true
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchDownScrollY = scrollY
            touchDownSelStart = selectionStart
            touchDownSelEnd = selectionEnd
        }

        // 2) tocar no chevron do gutter ou na pastilha "···" recolhe/expande
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = if (foldMode != FoldMode.NONE) foldHit(event.x, event.y) else null
                if (hit != null) {
                    foldDown = hit
                    foldDownX = event.x
                    foldDownY = event.y
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> if (foldDown != null) {
                if (abs(event.x - foldDownX) > touchSlop || abs(event.y - foldDownY) > touchSlop) foldDown = null
                return true
            }
            MotionEvent.ACTION_UP -> if (foldDown != null) {
                val r = foldDown
                foldDown = null
                if (r != null) toggleFold(r)
                return true
            }
            MotionEvent.ACTION_CANCEL -> if (foldDown != null) {
                foldDown = null
                return true
            }
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val handled = super.onTouchEvent(event)
                if (isScrollGesture()) userScrolled = true
                return handled
            }
            MotionEvent.ACTION_UP -> {
                if (isScrollGesture()) {
                    userScrolled = true
                    // Fim de um scroll não é um toque: não abre o teclado nem move o cursor
                    val cancel = MotionEvent.obtain(event)
                    cancel.action = MotionEvent.ACTION_CANCEL
                    super.onTouchEvent(cancel)
                    cancel.recycle()
                    return true
                }
                userScrolled = false // toque simples: o editor volta a seguir o cursor
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleScrub(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val (top, thumbH) = thumbGeometry() ?: return false
                val edgeStrip = event.x >= width - dp(20f)           // borda direita: pode agarrar mesmo escondido
                if (thumbAlpha <= 0.05f && !edgeStrip) return false
                val inZone = event.x >= width - dp(32f)
                val onThumb = event.y >= top - dp(16f) && event.y <= top + thumbH + dp(16f)
                if (!inZone || !onThumb) return false
                thumbDragging = true
                userScrolled = true
                thumbGrabOffset = (event.y - top).coerceIn(0f, thumbH)
                thumbFade?.cancel()
                thumbAlpha = 1f
                removeCallbacks(thumbHideRunnable)
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!thumbDragging) return false
                val range = computeVerticalScrollRange()
                val extent = computeVerticalScrollExtent()
                val trackTop = thumbTrackTop()
                val track = thumbTrackBottom() - trackTop
                val thumbH = maxOf(dp(44f), track * extent / range).coerceAtMost(track)
                val newTop = (event.y - thumbGrabOffset).coerceIn(trackTop, trackTop + track - thumbH)
                val fraction = if (track - thumbH <= 0f) 0f else (newTop - trackTop) / (track - thumbH)
                scrollTo(scrollX, (fraction * (range - extent)).toInt())
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!thumbDragging) return false
                thumbDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                postDelayed(thumbHideRunnable, 900L)
                invalidate()
                return true
            }
        }
        return false
    }

    /**
     * O construtor de TextView chama onTextChanged/onSelectionChanged/onScrollChanged antes de os
     * campos desta classe existirem. Este flag fica true só depois de todos terem sido inicializados.
     */
    private var foldReady = true

    companion object {
        /** Limites do tamanho da letra, iguais nos botões, nas Definições e na pinça. */
        const val MIN_FONT_SP = 10
        const val MAX_FONT_SP = 24

        /** Acima disto não se procuram zonas recolhíveis (evita trabalho inútil em ficheiros enormes). */
        private const val FOLD_MAX_CHARS = 1_500_000
        private val foldExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "fold-scan").apply { isDaemon = true }
        }
    }
}
