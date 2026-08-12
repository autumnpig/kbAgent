import { describe, expect, it } from 'vitest'
import { renderSafeMarkdown } from './safeMarkdown'

describe('renderSafeMarkdown', () => {
  it('escapes raw HTML and never creates scriptable URL schemes', () => {
    const html = renderSafeMarkdown('<img src=x onerror=alert(1)> [x](javascript:alert(1)) [y](data:text/html,bad)')
    expect(html).toContain('&lt;img')
    expect(html).not.toContain('<img')
    expect(html).not.toContain('href="javascript:')
    expect(html).not.toContain('href="data:')
  })

  it('allows only safe http links and adds isolation attributes', () => {
    expect(renderSafeMarkdown('[资料](https://example.com/a?q=1&x=2)')).toContain(
      'href="https://example.com/a?q=1&amp;x=2" target="_blank" rel="noopener noreferrer"',
    )
  })
})
