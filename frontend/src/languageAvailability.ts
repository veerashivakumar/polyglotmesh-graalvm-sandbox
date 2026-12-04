import type { LanguageCapability } from './api/health';
import type { CapabilityViewState } from './RuntimeCapabilitiesPanel';

export function languageAvailabilityLabel(status: LanguageCapability['status'] | undefined, state: CapabilityViewState): string {
  if (status) return status.replaceAll('_', ' ');
  return state === 'checking' ? 'Checking' : 'Not reported';
}
