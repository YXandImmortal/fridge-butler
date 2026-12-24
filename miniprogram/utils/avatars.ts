/** 系统预设头像选项 */
export interface AvatarOption {
  id: string;
  emoji: string;
  label: string;
}

export const AVATAR_OPTIONS: AvatarOption[] = [
  { id: "egg", emoji: "🥚", label: "鸡蛋" },
  { id: "ice", emoji: "🧊", label: "冰块" },
  { id: "leaf", emoji: "🌿", label: "绿叶" },
  { id: "milk", emoji: "🥛", label: "牛奶" },
  { id: "orange", emoji: "🍊", label: "橙子" },
  { id: "snowflake", emoji: "❄️", label: "雪花" },
];

/**
 * 根据头像 ID 获取预设头像配置，未知 ID 回退默认头像。
 */
export function getAvatarOption(avatarId?: string): AvatarOption {
  return AVATAR_OPTIONS.find((item) => item.id === avatarId) || AVATAR_OPTIONS[1];
}
