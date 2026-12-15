import { afterAll, describe, expect, it, vi } from 'vitest';

describe('translation resources', () => {
  afterAll(() => vi.unstubAllGlobals());

  it('sets the document language from the saved preference', async () => {
    vi.resetModules();
    vi.stubGlobal('localStorage', {
      getItem: () => 'en',
      setItem: () => undefined,
    });
    const documentElement = { lang: '' };
    vi.stubGlobal('document', { documentElement });
    await import('./i18n');
    expect(documentElement.lang).toBe('en');
  });

  it('keeps Spanish and English translation keys in sync', async () => {
    vi.stubGlobal('localStorage', {
      getItem: () => null,
      setItem: () => undefined,
    });
    const { default: i18n } = await import('./i18n');
    const resources = i18n.options.resources as Record<'es' | 'en', { translation: Record<string, unknown> }>;
    const spanishKeys = Object.keys(resources.es.translation).sort();
    const englishKeys = Object.keys(resources.en.translation).sort();

    expect(englishKeys).toEqual(spanishKeys);
  });
});
