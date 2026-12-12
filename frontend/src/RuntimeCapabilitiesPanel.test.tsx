import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { RuntimeCapabilitiesPanel } from './RuntimeCapabilitiesPanel';
import { languageAvailabilityLabel } from './languageAvailability';

const capabilities = {
  runtimeName: 'Interpreted', status: 'INITIALIZED' as const, runtimeVersion: 'Development Build', hostJavaVersion: '25',
  languages: [
    { id: 'js', displayName: 'JavaScript', status: 'AVAILABLE' as const, diagnostic: null },
    { id: 'python', displayName: 'Python', status: 'AVAILABLE' as const, diagnostic: null },
    { id: 'ruby', displayName: 'Ruby', status: 'NOT_INSTALLED' as const, diagnostic: 'Language is not installed.' },
  ], diagnostic: null,
};

describe('RuntimeCapabilitiesPanel', () => {
  it('does not leave sidebar language states checking after a failed request', () => {
    expect(languageAvailabilityLabel(undefined, 'checking')).toBe('Checking');
    expect(languageAvailabilityLabel(undefined, 'failed')).toBe('Not reported');
    expect(languageAvailabilityLabel('NOT_INSTALLED', 'ready')).toBe('NOT INSTALLED');
  });

  it('renders runtime and per-language states from the API response', () => {
    const html = renderToStaticMarkup(<RuntimeCapabilitiesPanel state="ready" capabilities={capabilities} />);
    expect(html).toContain('Polyglot runtime initialized');
    expect(html).toContain('AVAILABLE');
    expect(html).toContain('NOT INSTALLED');
  });

  it('shows runtime unavailable and capability request failure honestly', () => {
    const unavailable = renderToStaticMarkup(<RuntimeCapabilitiesPanel state="unavailable" capabilities={{
      ...capabilities, status: 'UNAVAILABLE', languages: capabilities.languages.map((language) => ({ ...language, status: 'NOT_CHECKED' })),
    }} />);
    expect(unavailable).toContain('Polyglot runtime unavailable');
    expect(unavailable).toContain('NOT CHECKED');
    const failed = renderToStaticMarkup(<RuntimeCapabilitiesPanel state="failed" error="Backend could not be reached." onRetry={() => {}} />);
    expect(failed).toContain('Capability request failed');
    expect(failed).toContain('Backend could not be reached.');
    expect(failed).toContain('Retry capability request');
  });
});
