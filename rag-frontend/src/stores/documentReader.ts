import { defineStore } from 'pinia'
import { shallowRef } from 'vue'
import type { ReaderTarget } from '@/types/documentReader'
export const useDocumentReaderStore = defineStore('document-reader', () => {
  const target = shallowRef<ReaderTarget | null>(null)
  let trigger: HTMLElement | null = null
  function open(value: ReaderTarget, event?: Event) {
    trigger = event?.currentTarget instanceof HTMLElement ? event.currentTarget
      : document.activeElement instanceof HTMLElement ? document.activeElement : null
    target.value = { ...value }
  }
  function close() { target.value = null }
  function restoreFocus() {
    if (target.value) return // Element Plus can release its trap before modelValue closes.
    if (!trigger?.isConnected) { trigger = null; return }
    if (document.activeElement !== trigger) trigger.focus({ preventScroll: true })
  }
  return { target, open, close, restoreFocus }
})
