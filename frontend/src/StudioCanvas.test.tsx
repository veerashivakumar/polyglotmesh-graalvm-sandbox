import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it, vi } from 'vitest';
import { examples, monacoLanguage, rememberDraft, StudioCanvas } from './StudioCanvas';

vi.mock('@monaco-editor/react', () => ({
  default: ({ value, language }: { value?: string; language?: string }) =>
    <div data-testid="monaco-editor" data-language={language}>{value}</div>,
}));

describe('StudioCanvas language support', () => {
  it('maps JavaScript, Python, Java, and Ruby to Monaco language identifiers', () => {
    expect(monacoLanguage).toEqual({
      javascript: 'javascript',
      python: 'python',
      java: 'java',
      ruby: 'ruby',
    });
  });

  it('provides a language-specific starter for every IDE tab', () => {
    expect(examples['Simple calculation'].javascript).toContain('const price');
    expect(examples['Simple calculation'].python).toContain('price = 100');
    expect(examples['Simple calculation'].java).toContain('int price');
    expect(examples['Simple calculation'].ruby).toContain('price = 100');
  });

  it('remembers drafts independently without mutating the existing draft map', () => {
    const initial = { javascript: 'console.log(1)', python: 'print(1)', java: 'Java draft', ruby: 'Ruby draft' };
    const next = rememberDraft(initial, 'python', 'print(2)');

    expect(next.python).toBe('print(2)');
    expect(initial.python).toBe('print(1)');
    expect(next.javascript).toBe(initial.javascript);
  });

  it('renders Monaco plus JavaScript and Python execution controls', () => {
    const html = renderToStaticMarkup(<StudioCanvas availableLanguages={['js', 'python']} />);
    expect(html).toContain('data-testid="monaco-editor"');
    expect(html).toContain('data-language="javascript"');
    expect(html).toContain('JavaScript');
    expect(html).toContain('Python');
    expect(html).toContain('RUN CODE');
  });
});
