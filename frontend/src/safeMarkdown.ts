const URL_PATTERN = /^(https?:\/\/)/i

export function renderSafeMarkdown(source: string) {
  const escaped = escapeHtml(source)
  return escaped
    .replace(/^### (.+)$/gm, '<h3>$1</h3>')
    .replace(/^## (.+)$/gm, '<h2>$1</h2>')
    .replace(/^# (.+)$/gm, '<h1>$1</h1>')
    .replace(/\*\*([^\n*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/`([^`\n]+)`/g, '<code>$1</code>')
    .replace(/\[([^\]\n]+)\]\(([^)\s]+)\)/g, (_match, label: string, rawUrl: string) => {
      const url = decodeEntities(rawUrl)
      return URL_PATTERN.test(url)
        ? `<a href="${escapeAttribute(url)}" target="_blank" rel="noopener noreferrer">${label}</a>`
        : `${label} (${rawUrl})`
    })
    .replace(/\n/g, '<br>')
}

function escapeHtml(value: string) {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function escapeAttribute(value: string) {
  return escapeHtml(value).replace(/`/g, '&#96;')
}

function decodeEntities(value: string) {
  return value.replace(/&amp;/g, '&')
}
