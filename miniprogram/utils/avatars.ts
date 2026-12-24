/** 系统预设头像选项（与 Web 端 frontend/public/avatars 保持一致） */
export interface AvatarOption {
  id: string;
  src: string;
  label: string;
}

const AVATAR_BASE = "/assets/avatars";

export const AVATAR_OPTIONS: AvatarOption[] = [
  { id: "egg", src: `${AVATAR_BASE}/egg.svg`, label: "鸡蛋" },
  { id: "ice", src: `${AVATAR_BASE}/ice.svg`, label: "冰块" },
  { id: "leaf", src: `${AVATAR_BASE}/leaf.svg`, label: "绿叶" },
  { id: "milk", src: `${AVATAR_BASE}/milk.svg`, label: "牛奶" },
  { id: "orange", src: `${AVATAR_BASE}/orange.svg`, label: "橙子" },
  { id: "snowflake", src: `${AVATAR_BASE}/snowflake.svg`, label: "雪花" },
];

/** 默认头像 ID */
export const DEFAULT_AVATAR_ID = "ice";

/**
 * 根据头像 ID 获取预设头像配置，未知 ID 回退默认头像。
 */
export function getAvatarOption(avatarId?: string): AvatarOption {
  return (
    AVATAR_OPTIONS.find((item) => item.id === avatarId) ??
    AVATAR_OPTIONS.find((item) => item.id === DEFAULT_AVATAR_ID) ??
    AVATAR_OPTIONS[0]
  );
}

/**
 * 判断是否为系统预设头像 ID。
 */
export function isPresetAvatar(avatarId?: string): boolean {
  return AVATAR_OPTIONS.some((item) => item.id === avatarId);
}

/**
 * 解析头像地址：预设 ID 返回内置 SVG；http(s) 链接按原地址渲染（与 Web 端 Avatar 组件一致）；
 * 其余情况回退默认头像。
 */
export function getAvatarSrc(avatar?: string): string {
  const value = (avatar || "").trim();
  if (/^https?:\/\//i.test(value)) {
    return value;
  }
  return getAvatarOption(value).src;
}
