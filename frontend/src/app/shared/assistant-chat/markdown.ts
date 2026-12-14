const ESCAPES: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' };

function inline(text: string): string {
  // Le code est mis de côté : ses étoiles et crochets ne sont pas de la mise en forme
  return text
    .split(/(`[^`]+`)/)
    .map((part) =>
      /^`[^`]+`$/.test(part)
        ? `<code>${part.slice(1, -1)}</code>`
        : part
            .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
            // Seuls les liens internes (« /courses/… ») deviennent cliquables
            .replace(/\[([^\]]+)\]\((\/(?![/\\])[^\s)]*)\)/g, '<a href="$2">$1</a>'),
    )
    .join('');
}

/**
 * Mise en forme des réponses de l'assistant : titres, listes, gras, code et liens internes. Le texte est échappé
 * avant tout : aucune balise venant du modèle n'est interprétée.
 */
export function renderMarkdown(source: string): string {
  const out: string[] = [];
  let list: 'ul' | 'ol' | null = null;
  let paragraph: string[] = [];
  let code: string[] = [];
  let inCode = false;

  const flush = () => {
    if (paragraph.length) out.push(`<p>${paragraph.join('<br>')}</p>`);
    paragraph = [];
    if (list) out.push(`</${list}>`);
    list = null;
  };
  const closeCode = () => {
    out.push(`<pre><code>${code.join('\n')}</code></pre>`);
    code = [];
    inCode = false;
  };

  for (const line of source.replace(/[&<>"]/g, (c) => ESCAPES[c]).split(/\r?\n/)) {
    if (/^\s*```/.test(line)) {
      if (inCode) {
        closeCode();
      } else {
        flush();
        inCode = true;
      }
      continue;
    }
    if (inCode) {
      code.push(line);
      continue;
    }
    const heading = /^#{1,6}\s+(.*)$/.exec(line);
    const item = /^\s*(?:([-*•])|(\d+)[.)])\s+(.*)$/.exec(line);
    if (heading) {
      flush();
      out.push(`<h4>${inline(heading[1])}</h4>`);
    } else if (item) {
      const kind = item[1] ? 'ul' : 'ol';
      if (list !== kind) {
        flush();
        // Une liste numérotée coupée par un paragraphe reprend à son numéro
        out.push(kind === 'ol' && item[2] !== '1' ? `<ol start="${item[2]}">` : `<${kind}>`);
        list = kind;
      }
      out.push(`<li>${inline(item[3])}</li>`);
    } else if (!line.trim()) {
      // Une ligne vide entre deux puces ne coupe pas la liste
      if (!list) flush();
    } else {
      if (list) flush();
      paragraph.push(inline(line));
    }
  }
  flush();
  if (inCode) closeCode(); // réponse coupée au milieu d'un bloc
  return out.join('');
}
