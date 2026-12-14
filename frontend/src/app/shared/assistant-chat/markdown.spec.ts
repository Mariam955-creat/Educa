import { renderMarkdown } from './markdown';

describe('renderMarkdown', () => {
  it('met en forme titres, listes, gras et code', () => {
    expect(renderMarkdown('## Plan\n\nVoici **deux** étapes :\n- lire `a*b*`\n\n- écrire\n\nFin')).toBe(
      '<h4>Plan</h4><p>Voici <strong>deux</strong> étapes :</p>' +
        '<ul><li>lire <code>a*b*</code></li><li>écrire</li></ul><p>Fin</p>',
    );
    expect(renderMarkdown('```python\nif a < b:\n  **x**\n```')).toBe(
      '<pre><code>if a &lt; b:\n  **x**</code></pre>',
    );
  });

  it('n’interprète aucune balise et ne lie que les pages du site', () => {
    expect(renderMarkdown('<img src=x onerror=alert(1)>')).not.toContain('<img');
    expect(renderMarkdown('[Git](/courses/git)')).toBe('<p><a href="/courses/git">Git</a></p>');
    for (const url of ['https://exemple.com', '//exemple.com', 'javascript:alert(1)']) {
      expect(renderMarkdown(`[x](${url})`)).not.toContain('<a');
    }
  });
});
