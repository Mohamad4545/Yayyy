package com.example.data

import java.util.Locale

class BasicInterpreter {

    fun executeBasicCode(code: String): List<String> {
        val output = mutableListOf<String>()
        val lines = code.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(" ", limit = 2)
                val lineNum = parts.getOrNull(0)?.toIntOrNull()
                if (lineNum != null) {
                    Pair(lineNum, parts.getOrNull(1)?.trim() ?: "")
                } else {
                    null
                }
            }
            .sortedBy { it.first }

        if (lines.isEmpty()) {
            return listOf("Error: No numbered lines found. Example: 10 PRINT \"HI\"")
        }

        val variables = mutableMapOf<String, Double>()
        // Holds loop index and target line counter
        // Each entry: loopVar -> LoopInfo(targetLineIndex, step, limit)
        data class LoopInfo(val returnIndex: Int, val limit: Double, val step: Double = 1.0)
        val activeLoops = mutableMapOf<String, LoopInfo>()

        var ip = 0
        val maxExecutionCount = 1000 // avoid infinite program loops
        var executionsCount = 0

        while (ip < lines.size) {
            executionsCount++
            if (executionsCount > maxExecutionCount) {
                output.add("--- Program interrupted: Loop safety threshold exceeded! ---")
                break
            }

            val (_, statement) = lines[ip]
            val upper = statement.uppercase(Locale.ENGLISH).trim()

            try {
                when {
                    upper.startsWith("PRINT") -> {
                        val exprList = statement.substring(5).trim()
                        val printedText = parsePrintExpression(exprList, variables)
                        output.add(printedText)
                        ip++
                    }
                    upper.startsWith("LET") -> {
                        val assign = statement.substring(3).trim()
                        val parts = assign.split("=")
                        if (parts.size == 2) {
                            val varName = parts[0].trim()
                            val exprVal = evaluateMath(parts[1].trim(), variables)
                            variables[varName] = exprVal
                        }
                        ip++
                    }
                    upper.startsWith("GOTO") -> {
                        val targetLineNum = statement.substring(4).trim().toIntOrNull()
                        val targetIdx = lines.indexOfFirst { it.first == targetLineNum }
                        if (targetIdx != -1) {
                            ip = targetIdx
                        } else {
                            output.add("Error line $ip: GOTO non-existent line $targetLineNum")
                            ip++
                        }
                    }
                    upper.startsWith("FOR") -> {
                        // FOR I = 1 TO 5
                        val clause = statement.substring(3).trim()
                        val parts = clause.split("TO")
                        if (parts.size == 2) {
                            val assignParts = parts[0].split("=")
                            if (assignParts.size == 2) {
                                val varName = assignParts[0].trim()
                                val startVal = evaluateMath(assignParts[1].trim(), variables)
                                val endVal = evaluateMath(parts[1].trim(), variables)
                                variables[varName] = startVal
                                activeLoops[varName] = LoopInfo(ip + 1, endVal)
                            }
                        }
                        ip++
                    }
                    upper.startsWith("NEXT") -> {
                        val varName = statement.substring(4).trim()
                        val loopInfo = activeLoops[varName]
                        if (loopInfo != null) {
                            val currVal = variables[varName] ?: 0.0
                            val newVal = currVal + loopInfo.step
                            variables[varName] = newVal
                            if (newVal <= loopInfo.limit) {
                                ip = loopInfo.returnIndex
                            } else {
                                activeLoops.remove(varName)
                                ip++
                            }
                        } else {
                            ip++
                        }
                    }
                    upper == "END" -> {
                        break
                    }
                    else -> {
                        // Support raw assignments without LET, like I = I + 1
                        val parts = statement.split("=")
                        if (parts.size == 2) {
                            val varName = parts[0].trim()
                            if (varName.all { it.isLetter() }) {
                                val exprVal = evaluateMath(parts[1].trim(), variables)
                                variables[varName] = exprVal
                            }
                        }
                        ip++
                    }
                }
            } catch (e: Exception) {
                output.add("Runtime error on execution point ${lines[ip].first}: ${e.message}")
                ip++
            }
        }
        return output
    }

    private fun parsePrintExpression(expr: String, vars: Map<String, Double>): String {
        if (expr.isEmpty()) return ""
        val sb = StringBuilder()

        var inQuote = false
        val currentToken = StringBuilder()

        var i = 0
        while (i < expr.size) {
            val char = expr[i]
            if (char == '"') {
                if (inQuote) {
                    sb.append(currentToken.toString())
                    currentToken.clear()
                    inQuote = false
                } else {
                    inQuote = true
                }
            } else if (char == ';' || char == ',') {
                if (inQuote) {
                    currentToken.append(char)
                } else {
                    val tok = currentToken.toString().trim()
                    if (tok.isNotEmpty()) {
                        sb.append(evaluateSubPrint(tok, vars))
                        currentToken.clear()
                    }
                }
            } else {
                currentToken.append(char)
            }
            i++
        }

        val finalTok = currentToken.toString().trim()
        if (finalTok.isNotEmpty() && !inQuote) {
            sb.append(evaluateSubPrint(finalTok, vars))
        } else if (inQuote) {
            sb.append(finalTok)
        }

        return sb.toString()
    }

    private fun evaluateSubPrint(token: String, vars: Map<String, Double>): String {
        val d = vars[token]
        if (d != null) {
            // print double, drop decimal if integer
            return if (d == d.toInt().toDouble()) d.toInt().toString() else d.toString()
        }
        val mathVal = try { evaluateMath(token, vars) } catch (e: Exception) { null }
        if (mathVal != null) {
            return if (mathVal == mathVal.toInt().toDouble()) mathVal.toInt().toString() else mathVal.toString()
        }
        return token
    }

    private fun evaluateMath(expr: String, vars: Map<String, Double>): Double {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return 0.0

        // Parse addition / subtraction
        // Very basic simple expression parser
        val d = trimmed.toDoubleOrNull()
        if (d != null) return d

        val v = vars[trimmed]
        if (v != null) return v

        // Simple single operation support e.g. X + 1, I * 2
        listOf('+', '-', '*', '/').forEach { op ->
            val idx = trimmed.indexOf(op)
            if (idx != -1 && idx > 0 && idx < trimmed.length - 1) {
                val left = evaluateMath(trimmed.substring(0, idx), vars)
                val right = evaluateMath(trimmed.substring(idx + 1), vars)
                return when (op) {
                    '+' -> left + right
                    '-' -> left - right
                    '*' -> left * right
                    '/' -> if (right != 0.0) left / right else 0.0
                    else -> 0.0
                }
            }
        }

        return 0.0
    }
}

// Inline extension function to get length of string as size for compliance
private val String.size: Int
    get() = this.length
