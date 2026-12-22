#!/usr/bin/env node
import assert from 'node:assert/strict'
import { readFileSync, writeFileSync, readdirSync, statSync } from 'node:fs'
import { dirname, extname, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const DEFAULT_ROOTS = ['backend/e-aio', 'frontend']
const EXTENSIONS = new Set(['.java', '.js', '.mjs', '.cjs', '.jsx', '.ts', '.tsx', '.vue', '.css', '.scss', '.sass', '.less', '.html', '.htm', '.sql'])
const SKIP_DIRS = new Set(['node_modules', 'target', 'dist', 'build', 'coverage', '.git', '.idea', '.vscode'])
const PRESERVE = /eslint-|@ts-(?:ignore|expect-error|check|nocheck)|webpackChunkName|@vite-ignore|istanbul ignore|prettier-ignore|stylelint-|@jsx|@license|@preserve|SPDX-License-Identifier|Copyright|^\/\/\/\s*<reference/
const REGEX_KEYWORDS = new Set(['return', 'typeof', 'instanceof', 'in', 'of', 'case', 'delete', 'void', 'throw', 'new', 'else', 'do', 'yield', 'await'])
const NO_REGEX_AFTER = new Set(['string', 'number', 'regex', 'id', ')', ']', '}', '++', '--'])

function addRange(ranges, text, start, end, kind) {
  if (!PRESERVE.test(text.slice(start, end))) ranges.push({ start, end, kind })
}

function findBlockEnd(text, start) {
  const end = text.indexOf('*/', start + 2)
  if (end === -1) throw new Error('unterminated block comment')
  return end + 2
}

function scanJava(text) {
  const ranges = []
  let i = 0
  while (i < text.length) {
    const c = text[i]
    if (c === '/' && text[i + 1] === '/') {
      let end = text.indexOf('\n', i)
      if (end === -1) end = text.length
      addRange(ranges, text, i, end, 'line')
      i = end
      continue
    }
    if (c === '/' && text[i + 1] === '*') {
      const end = findBlockEnd(text, i)
      addRange(ranges, text, i, end, 'block')
      i = end
      continue
    }
    if (c === '"') {
      if (text.startsWith('"""', i)) {
        i += 3
        while (i < text.length) {
          if (text[i] === '\\') {
            i += 2
            continue
          }
          if (text.startsWith('"""', i)) {
            i += 3
            break
          }
          i++
        }
        continue
      }
      i++
      while (i < text.length) {
        if (text[i] === '\\') {
          i += 2
          continue
        }
        if (text[i] === '"') {
          i++
          break
        }
        i++
      }
      continue
    }
    if (c === "'") {
      i++
      while (i < text.length) {
        if (text[i] === '\\') {
          i += 2
          continue
        }
        if (text[i] === "'") {
          i++
          break
        }
        i++
      }
      continue
    }
    i++
  }
  return ranges
}

function scanRegexLiteral(text, start) {
  let i = start + 1
  let inClass = false
  while (i < text.length) {
    const c = text[i]
    if (c === '\\') {
      i += 2
      continue
    }
    if (c === '\n' || c === '\r') return -1
    if (c === '[') inClass = true
    else if (c === ']') inClass = false
    else if (c === '/' && !inClass) {
      i++
      while (i < text.length && /[a-z]/i.test(text[i])) i++
      return i
    }
    i++
  }
  return -1
}

function scanJs(text) {
  const ranges = []
  const stack = [{ type: 'code', braces: 0, template: false }]
  let prev = ''
  let i = 0
  while (i < text.length) {
    const top = stack[stack.length - 1]
    const c = text[i]
    if (top.type === 'template') {
      if (c === '\\') {
        i += 2
        continue
      }
      if (c === '`') {
        stack.pop()
        prev = 'string'
        i++
        continue
      }
      if (c === '$' && text[i + 1] === '{') {
        stack.push({ type: 'code', braces: 0, template: true })
        prev = '{'
        i += 2
        continue
      }
      i++
      continue
    }
    if (/\s/.test(c)) {
      i++
      continue
    }
    if (c === '/' && text[i + 1] === '/') {
      let end = text.indexOf('\n', i)
      if (end === -1) end = text.length
      addRange(ranges, text, i, end, 'line')
      i = end
      continue
    }
    if (c === '/' && text[i + 1] === '*') {
      const end = findBlockEnd(text, i)
      addRange(ranges, text, i, end, 'block')
      i = end
      continue
    }
    if (c === '"' || c === "'") {
      const quote = c
      i++
      while (i < text.length) {
        if (text[i] === '\\') {
          i += 2
          continue
        }
        if (text[i] === quote) {
          i++
          break
        }
        i++
      }
      prev = 'string'
      continue
    }
    if (c === '`') {
      stack.push({ type: 'template' })
      i++
      continue
    }
    if (c === '/' && !NO_REGEX_AFTER.has(prev)) {
      const end = scanRegexLiteral(text, i)
      if (end !== -1) {
        i = end
        prev = 'regex'
        continue
      }
    }
    if (c === '{') {
      top.braces++
      prev = '{'
      i++
      continue
    }
    if (c === '}') {
      if (top.braces > 0) top.braces--
      else if (top.template) stack.pop()
      prev = '}'
      i++
      continue
    }
    if (/[A-Za-z_$]/.test(c) || c.charCodeAt(0) > 127) {
      let j = i + 1
      while (j < text.length && (/[\w$]/.test(text[j]) || text.charCodeAt(j) > 127)) j++
      const word = text.slice(i, j)
      prev = REGEX_KEYWORDS.has(word) ? word : 'id'
      i = j
      continue
    }
    if (/[0-9]/.test(c)) {
      let j = i + 1
      while (j < text.length && /[\w.]/.test(text[j])) j++
      prev = 'number'
      i = j
      continue
    }
    if ((c === '+' || c === '-') && text[i + 1] === c) {
      prev = c + c
      i += 2
      continue
    }
    prev = c
    i++
  }
  return ranges
}

function scanCss(text, allowLineComments) {
  const ranges = []
  let i = 0
  while (i < text.length) {
    const c = text[i]
    if (c === '/' && text[i + 1] === '*') {
      const end = findBlockEnd(text, i)
      addRange(ranges, text, i, end, 'block')
      i = end
      continue
    }
    if (allowLineComments && c === '/' && text[i + 1] === '/') {
      let end = text.indexOf('\n', i)
      if (end === -1) end = text.length
      addRange(ranges, text, i, end, 'line')
      i = end
      continue
    }
    if (c === '"' || c === "'") {
      const quote = c
      i++
      while (i < text.length) {
        if (text[i] === '\\') {
          i += 2
          continue
        }
        if (text[i] === quote) {
          i++
          break
        }
        i++
      }
      continue
    }
    if (/[A-Za-z_-]/.test(c)) {
      let j = i + 1
      while (j < text.length && /[\w-]/.test(text[j])) j++
      const word = text.slice(i, j).toLowerCase()
      if (word === 'url') {
        let k = j
        while (k < text.length && /\s/.test(text[k])) k++
        if (text[k] === '(') {
          k++
          while (k < text.length && text[k] !== ')') {
            if (text[k] === '"' || text[k] === "'") {
              const quote = text[k]
              k++
              while (k < text.length) {
                if (text[k] === '\\') {
                  k += 2
                  continue
                }
                if (text[k] === quote) {
                  k++
                  break
                }
                k++
              }
              continue
            }
            if (text[k] === '\\') {
              k += 2
              continue
            }
            k++
          }
          i = k < text.length ? k + 1 : k
          continue
        }
      }
      i = j
      continue
    }
    i++
  }
  return ranges
}

function scanSql(text) {
  const ranges = []
  let i = 0
  while (i < text.length) {
    const c = text[i]
    if (c === '-' && text[i + 1] === '-') {
      let end = text.indexOf('\n', i)
      if (end === -1) end = text.length
      addRange(ranges, text, i, end, 'line')
      i = end
      continue
    }
    if (c === '/' && text[i + 1] === '*') {
      const end = findBlockEnd(text, i)
      addRange(ranges, text, i, end, 'block')
      i = end
      continue
    }
    if (c === "'" || c === '"') {
      const quote = c
      i++
      while (i < text.length) {
        if (text[i] === '\\') {
          i += 2
          continue
        }
        if (text[i] === quote) {
          if (text[i + 1] === quote) {
            i += 2
            continue
          }
          i++
          break
        }
        i++
      }
      continue
    }
    if (c === '$') {
      const m = /^\$([A-Za-z_][A-Za-z0-9_]*)?\$/.exec(text.slice(i))
      if (m) {
        const close = text.indexOf(m[0], i + m[0].length)
        i = close === -1 ? text.length : close + m[0].length
        continue
      }
    }
    i++
  }
  return ranges
}

function applyRanges(text, ranges) {
  if (ranges.length === 0) return text
  ranges.sort((a, b) => a.start - b.start)
  let out = ''
  let pos = 0
  for (const range of ranges) {
    let { start, end, kind } = range
    if (start < pos) continue
    const lineStart = text.lastIndexOf('\n', start - 1) + 1
    const lineEndIdx = text.indexOf('\n', end)
    const lineEnd = lineEndIdx === -1 ? text.length : lineEndIdx
    const before = text.slice(lineStart, start)
    const after = text.slice(end, lineEnd)
    let dropLines = false
    if (kind === 'line') {
      if (/^[ \t\r]*$/.test(before)) {
        start = lineStart
        end = lineEndIdx === -1 ? text.length : lineEndIdx + 1
        dropLines = true
      } else {
        while (start > lineStart && /[ \t]/.test(text[start - 1])) start--
      }
    } else if (/^[ \t\r]*$/.test(before)) {
      if (/^[ \t\r]*$/.test(after)) {
        start = lineStart
        end = lineEndIdx === -1 ? text.length : lineEndIdx + 1
        dropLines = true
      } else {
        while (start > lineStart && /[ \t]/.test(text[start - 1])) start--
      }
    } else if (/^[ \t\r]*$/.test(after)) {
      while (start > lineStart && /[ \t]/.test(text[start - 1])) start--
    }
    out += text.slice(pos, start)
    if (!dropLines && kind === 'block') {
      const removed = text.slice(start, end)
      const newlines = (removed.match(/\n/g) || []).length
      if (newlines > 0) {
        out = out.replace(/[ \t]+$/, '')
        out += '\n'.repeat(newlines)
      } else {
        const prevChar = out.length ? out[out.length - 1] : ''
        const nextChar = text[end] || ''
        if (prevChar && nextChar && !/\s/.test(prevChar) && !/\s/.test(nextChar)) out += ' '
      }
    }
    pos = end
  }
  out += text.slice(pos)
  return out
}

function stripMarkup(text) {
  let out = ''
  let segmentStart = 0
  let i = 0
  while (i < text.length) {
    const lt = text.indexOf('<', i)
    if (lt === -1) break
    if (text.startsWith('<!--', lt)) {
      const endIdx = text.indexOf('-->', lt + 4)
      if (endIdx === -1) throw new Error('unterminated HTML comment')
      const end = endIdx + 3
      const comment = text.slice(lt, end)
      if (PRESERVE.test(comment)) {
        i = end
        continue
      }
      const lineStart = text.lastIndexOf('\n', lt - 1) + 1
      const lineEndIdx = text.indexOf('\n', end)
      const lineEnd = lineEndIdx === -1 ? text.length : lineEndIdx
      if (/^[ \t\r]*$/.test(text.slice(lineStart, lt)) && /^[ \t\r]*$/.test(text.slice(end, lineEnd))) {
        out += text.slice(segmentStart, lineStart)
        segmentStart = lineEndIdx === -1 ? text.length : lineEndIdx + 1
        i = segmentStart
      } else {
        out += text.slice(segmentStart, lt)
        segmentStart = end
        i = end
      }
      continue
    }
    const open = /^<(script|style)\b[^>]*>/i.exec(text.slice(lt, lt + 512))
    if (open) {
      const openEnd = lt + open[0].length
      const tag = open[1].toLowerCase()
      const closeRe = new RegExp(`</${tag}\\s*>`, 'gi')
      closeRe.lastIndex = openEnd
      const close = closeRe.exec(text)
      if (!close) throw new Error(`unterminated <${tag}>`)
      out += text.slice(segmentStart, openEnd)
      const body = text.slice(openEnd, close.index)
      const langMatch = open[0].match(/\blang\s*=\s*["']?([\w-]+)/i)
      const lang = (langMatch ? langMatch[1] : tag === 'style' ? 'css' : 'js').toLowerCase()
      out += tag === 'script'
        ? applyRanges(body, scanJs(body))
        : applyRanges(body, scanCss(body, /^(scss|sass|less)$/.test(lang)))
      out += close[0]
      segmentStart = closeRe.lastIndex
      i = segmentStart
      continue
    }
    i = lt + 1
  }
  out += text.slice(segmentStart)
  return out
}

function stripFile(text, ext) {
  if (ext === '.java') return applyRanges(text, scanJava(text))
  if (ext === '.js' || ext === '.mjs' || ext === '.cjs' || ext === '.jsx' || ext === '.ts' || ext === '.tsx') return applyRanges(text, scanJs(text))
  if (ext === '.vue' || ext === '.html' || ext === '.htm') return stripMarkup(text)
  if (ext === '.css') return applyRanges(text, scanCss(text, false))
  if (ext === '.scss' || ext === '.sass' || ext === '.less') return applyRanges(text, scanCss(text, true))
  if (ext === '.sql') return applyRanges(text, scanSql(text))
  return text
}

function walk(path, files) {
  const stat = statSync(path)
  if (stat.isDirectory()) {
    if (SKIP_DIRS.has(path.split(/[\\/]/).pop())) return
    for (const entry of readdirSync(path)) walk(join(path, entry), files)
    return
  }
  if (EXTENSIONS.has(extname(path).toLowerCase())) files.push(path)
}

function selfTest() {
  assert.equal(
    stripFile('/** doc */\npackage a; // hi\nclass A { String s = "http://x/*y*/"; char c = \'/\'; String t = """\nline // not\n/* not */\n"""; int x = 1/*c*/+2; }\n', '.java'),
    'package a;\nclass A { String s = "http://x/*y*/"; char c = \'/\'; String t = """\nline // not\n/* not */\n"""; int x = 1 +2; }\n',
  )
  assert.equal(
    stripFile("const re = /https?:\\/\\//; const d = a / b; const s = '/* no */'; // gone\n/* gone2 */\nconst t = `x ${1 /* c */ + 2} y // z`;\n", '.js'),
    "const re = /https?:\\/\\//; const d = a / b; const s = '/* no */';\nconst t = `x ${1  + 2} y // z`;\n",
  )
  assert.equal(stripFile('a/*x*/b\n', '.js'), 'a b\n')
  assert.equal(stripFile('a { background: url(http://x/*y*/); } /* gone */\n', '.css'), 'a { background: url(http://x/*y*/); }\n')
  assert.equal(stripFile('SELECT \'--x\', $$/* y */$$; -- gone\n/* gone2 */ SELECT 1;\n', '.sql'), "SELECT '--x', $$/* y */$$;\n SELECT 1;\n")
  assert.equal(
    stripFile('<template>\n  <!-- hi -->\n  <div>{{ a }}</div>\n</template>\n<script setup>\nconst x = 1 // c\n/* d */\n</script>\n<style scoped>\n/* e */\na { color: red; } /* f */\n</style>\n', '.vue'),
    '<template>\n  <div>{{ a }}</div>\n</template>\n<script setup>\nconst x = 1\n</script>\n<style scoped>\na { color: red; }\n</style>\n',
  )
  assert.equal(
    stripFile('foo()\n// eslint-disable-next-line\nbar()\n', '.js'),
    'foo()\n// eslint-disable-next-line\nbar()\n',
  )
  console.log('self-test ok')
}

function main() {
  const args = process.argv.slice(2)
  if (args.includes('--self-test')) {
    selfTest()
    return
  }
  if (args.includes('--help') || args.includes('-h')) {
    console.log('usage: node scripts/remove-comments.mjs [--check] [--self-test] [paths...]')
    return
  }
  const check = args.includes('--check')
  const paths = args.filter((arg) => !arg.startsWith('-')).map((arg) => resolve(process.cwd(), arg))
  const roots = paths.length ? paths : DEFAULT_ROOTS.map((root) => resolve(ROOT, root))
  const files = []
  for (const root of roots) walk(root, files)
  const changed = []
  for (const file of files) {
    const ext = extname(file).toLowerCase()
    const text = readFileSync(file, 'utf8')
    let next
    try {
      next = stripFile(text, ext)
    } catch (error) {
      throw new Error(`${relative(ROOT, file)}: ${error.message}`)
    }
    if (next === text) continue
    changed.push(file)
    if (!check) writeFileSync(file, next)
  }
  for (const file of changed) console.log(relative(ROOT, file))
  console.log(`${check ? 'would change' : 'changed'}: ${changed.length} file(s)`)
  if (check && changed.length > 0) process.exitCode = 1
}

main()
