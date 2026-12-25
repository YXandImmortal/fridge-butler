/**
 * 轻量 Markdown → rich-text HTML 转换。
 * 只支持 AI 回复常用的子集：段落、标题、加粗、行内代码、无序列表、换行。
 * 文本先做 HTML 转义，再套用标签，避免把模型输出当成 HTML 解析。
 */

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function formatInline(text: string): string {
  return text
    .replace(/`([^`]+)`/g, "<code>$1</code>")
    .replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
}

/**
 * 把 Markdown 文本转换成 rich-text 可用的 HTML 字符串。
 */
export function markdownToHtml(source: string): string {
  if (!source) {
    return "";
  }
  const lines = source.replace(/\r\n/g, "\n").split("\n");
  const html: string[] = [];
  let paragraph: string[] = [];
  let inList = false;

  const flushParagraph = () => {
    if (paragraph.length > 0) {
      html.push("<p>" + paragraph.join("<br>") + "</p>");
      paragraph = [];
    }
  };
  const closeList = () => {
    if (inList) {
      html.push("</ul>");
      inList = false;
    }
  };

  for (const rawLine of lines) {
    const line = escapeHtml(rawLine.trim());
    if (!line) {
      flushParagraph();
      closeList();
      continue;
    }

    const heading = /^(#{1,3})\s+(.*)$/.exec(line);
    if (heading) {
      flushParagraph();
      closeList();
      const level = Math.min(heading[1].length + 2, 6);
      html.push("<h" + level + ">" + formatInline(heading[2]) + "</h" + level + ">");
      continue;
    }

    const listItem = /^[-*]\s+(.*)$/.exec(line);
    if (listItem) {
      flushParagraph();
      if (!inList) {
        html.push("<ul>");
        inList = true;
      }
      html.push("<li>" + formatInline(listItem[1]) + "</li>");
      continue;
    }

    closeList();
    paragraph.push(formatInline(line));
  }

  flushParagraph();
  closeList();
  return html.join("");
}
