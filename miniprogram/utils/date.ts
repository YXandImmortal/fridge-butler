/**
 * 把后端返回的时间字符串格式化为本地时间「YYYY-MM-DD HH:mm」。
 * 支持 ISO 8601（带 Z 或时区偏移）与「YYYY-MM-DD HH:mm:ss」两种形态。
 */
export function formatDateTime(value?: string | null): string {
  if (value === undefined || value === null) {
    return "";
  }
  const text = String(value).trim();
  if (!text) {
    return "";
  }
  const matched = /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/.exec(text);
  if (!matched) {
    return text;
  }
  const plain = `${matched[1]}-${matched[2]}-${matched[3]} ${matched[4]}:${matched[5]}`;
  if (!/(Z|[+-]\d{2}:?\d{2})$/.test(text)) {
    return plain;
  }
  const date = new Date(text.replace(" ", "T"));
  if (Number.isNaN(date.getTime())) {
    return plain;
  }
  const pad = (input: number) => String(input).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/**
 * 数量展示：最多保留两位小数，去掉末尾多余的 0。
 */
export function formatNumber(value?: number | string | null): string {
  if (value === undefined || value === null || value === "") {
    return "";
  }
  const numeric = Number(value);
  if (!Number.isFinite(numeric)) {
    return String(value);
  }
  return numeric.toFixed(2).replace(/\.?0+$/, "");
}
