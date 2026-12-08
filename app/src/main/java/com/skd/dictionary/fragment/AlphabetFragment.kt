package com.skd.dictionary.fragment

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.skd.dictionary.R
import com.skd.dictionary.adapter.LetterAdapter
import com.skd.dictionary.view.TracingView

/**
 * "Learn ABC" tab. The user picks a letter, then either traces over its shadow
 * or writes it on a blank board.
 */
class AlphabetFragment : Fragment(R.layout.fragment_alphabet) {

    private var letterIndex = 0
    private var isLowercase = false
    private var isTracing = true

    private var tracingView: TracingView? = null
    private var tvHint: TextView? = null
    private var rvLetters: RecyclerView? = null
    private lateinit var letterAdapter: LetterAdapter

    private val letters: List<Char>
        get() = if (isLowercase) ('a'..'z').toList() else ('A'..'Z').toList()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        tracingView = view.findViewById(R.id.tracingView)
        tvHint = view.findViewById(R.id.tvTracingHint)

        letterAdapter = LetterAdapter { selectLetter(it) }
        rvLetters = view.findViewById<RecyclerView>(R.id.rvLetters).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = letterAdapter
            itemAnimator = null
        }

        view.findViewById<MaterialButtonToggleGroup>(R.id.toggleMode).apply {
            check(if (isTracing) R.id.btnModeTrace else R.id.btnModeWrite)
            addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (isChecked) {
                    isTracing = checkedId == R.id.btnModeTrace
                    showMode()
                }
            }
        }

        view.findViewById<MaterialButtonToggleGroup>(R.id.toggleCase).apply {
            check(if (isLowercase) R.id.btnLowercase else R.id.btnUppercase)
            addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (isChecked) {
                    isLowercase = checkedId == R.id.btnLowercase
                    selectLetter(letterIndex)
                }
            }
        }

        view.findViewById<View>(R.id.btnPrevLetter).setOnClickListener { selectLetter(letterIndex - 1) }
        view.findViewById<View>(R.id.btnNextLetter).setOnClickListener { selectLetter(letterIndex + 1) }
        view.findViewById<View>(R.id.btnClearBoard).setOnClickListener { tracingView?.clear() }

        showMode()
        selectLetter(letterIndex)
    }

    /** Selects a letter, wrapping around from Z to A and back. */
    private fun selectLetter(index: Int) {
        val current = letters
        letterIndex = Math.floorMod(index, current.size)
        tracingView?.letter = current[letterIndex]
        letterAdapter.submit(current, letterIndex)
        rvLetters?.scrollToPosition(letterIndex)
        showMode()
    }

    private fun showMode() {
        tracingView?.showShadow = isTracing
        tvHint?.text = if (isTracing) {
            getString(R.string.hint_trace)
        } else {
            getString(R.string.hint_write, letters[letterIndex].toString())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        tracingView = null
        tvHint = null
        rvLetters = null
    }
}
