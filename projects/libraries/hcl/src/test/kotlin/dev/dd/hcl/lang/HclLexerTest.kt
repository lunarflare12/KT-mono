package dev.dd.hcl.lang

import com.intellij.lexer.Lexer
import com.intellij.psi.TokenType
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

/** Лексемы основного лексера и лексера шаблонов. */
class HclLexerTest :
    StringSpec({
        "string with nested interpolation is one token" {
            tokens(HclLexer(), "x = \"a-\${foo(\"}\")}-b\"") shouldBe
                listOf("IDENTIFIER:x", "=:=", "STRING:\"a-\${foo(\"}\")}-b\"")
        }

        "heredoc is one token" {
            tokens(HclLexer(), "x = <<-EOT\n  hello \${local.a}\n  EOT\ny = 1") shouldBe
                listOf("IDENTIFIER:x", "=:=", "HEREDOC:<<-EOT\n  hello \${local.a}\n  EOT", "IDENTIFIER:y", "=:=", "NUMBER:1")
        }

        "identifiers with dashes and operators" {
            tokens(HclLexer(), "a-b == c && !d => ...") shouldBe
                listOf("IDENTIFIER:a-b", "OPERATOR:==", "IDENTIFIER:c", "OPERATOR:&&", "OPERATOR:!", "IDENTIFIER:d", "=>:=>", "...:...")
        }

        "comments" {
            tokens(HclLexer(), "# one\n// two\n/* three */") shouldBe
                listOf("LINE_COMMENT:# one", "LINE_COMMENT:// two", "BLOCK_COMMENT:/* three */")
        }

        "unterminated interpolation stops at newline" {
            tokens(HclLexer(), "x = \"\${a\ny = 1") shouldBe
                listOf("IDENTIFIER:x", "=:=", "STRING:\"\${a", "IDENTIFIER:y", "=:=", "NUMBER:1")
        }

        "template tokens" {
            tokens(HclTemplateLexer(), "\"a\${b.c}d\$\${e}\"") shouldBe
                listOf(
                    "QUOTE:\"",
                    "TEMPLATE_TEXT:a",
                    "\${:\${",
                    "IDENTIFIER:b",
                    ".:.",
                    "IDENTIFIER:c",
                    "TEMPLATE_END:}",
                    "TEMPLATE_TEXT:d\$\${e}",
                    "QUOTE:\"",
                )
        }

        "heredoc template tokens" {
            tokens(HclTemplateLexer(), "<<EOT\nx \${y}\nEOT") shouldBe
                listOf(
                    "HEREDOC_HEADER:<<EOT\n",
                    "TEMPLATE_TEXT:x ",
                    "\${:\${",
                    "IDENTIFIER:y",
                    "TEMPLATE_END:}",
                    "TEMPLATE_TEXT:\n",
                    "HEREDOC_END:EOT",
                )
        }
    })

/** Лексемы текста без пробелов в виде `ТИП:текст`. */
private fun tokens(
    lexer: Lexer,
    text: String,
): List<String> {
    lexer.start(text)
    val result = mutableListOf<String>()
    while (lexer.tokenType != null) {
        if (lexer.tokenType != TokenType.WHITE_SPACE) result += "${lexer.tokenType}:${lexer.tokenText}"
        lexer.advance()
    }
    return result
}
