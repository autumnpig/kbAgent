import { describe, expect, it } from 'vitest'
import { parseSseStream } from './sse'

function stream(chunks: Uint8Array[]) {
  return new ReadableStream<Uint8Array>({
    start(controller) {
      chunks.forEach((chunk) => controller.enqueue(chunk))
      controller.close()
    },
  })
}

describe('parseSseStream', () => {
  it('decodes split Chinese UTF-8, multiline data, CRLF and ignores heartbeat', async () => {
    const encoded = new TextEncoder().encode(': ping\r\n\r\nevent: delta\r\nid: 2\r\ndata: {"text":"地质\r\ndata: 灾害"}\r\n\r\n')
    const frames: unknown[] = []
    await parseSseStream(stream([encoded.slice(0, 45), encoded.slice(45, 49), encoded.slice(49)]), (frame) => {
      frames.push(frame)
    })
    expect(frames).toEqual([{ event: 'delta', id: '2', data: '{"text":"地质\n灾害"}' }])
  })

  it('propagates abort/read errors and releases the reader', async () => {
    const aborted = new ReadableStream<Uint8Array>({ pull() { throw new DOMException('stopped', 'AbortError') } })
    await expect(parseSseStream(aborted, () => undefined)).rejects.toMatchObject({ name: 'AbortError' })
    expect(aborted.locked).toBe(false)
  })
})
