/**
 * 选图、压缩与 base64 编码。
 *
 * 图片只在本机处理：用 Canvas 2D 缩放到最大边 1280 后按质量逐级导出 JPEG，
 * 再转成 base64 随识别请求一次性提交，服务端不落盘。
 */

/** 压缩后的最大边长（像素） */
const MAX_SIDE = 1280;

/** 压缩后的目标体积上限（字节） */
const MAX_BYTES = 900 * 1024;

/** 原始文件体积上限（字节） */
const MAX_SOURCE_BYTES = 20 * 1024 * 1024;

/** 导出质量梯度，体积仍超标时逐级降低 */
const QUALITY_STEPS = [0.85, 0.72, 0.6];

/** base64 字符串长度上限，与后端入参校验保持一致 */
const MAX_BASE64_LENGTH = 6_000_000;

/** 准备好的图片 */
export interface PreparedImage {
  /** 不含 data URI 前缀的 base64 */
  base64: string;
  /** 图片 MIME 类型（压缩后统一为 JPEG） */
  mimeType: string;
  /** 预览用临时文件路径 */
  tempFilePath: string;
  /** 压缩后的体积（字节） */
  bytes: number;
}

/** 图片处理失败；cancelled 为 true 表示用户主动取消 */
export class ImagePrepareError extends Error {
  readonly cancelled: boolean;

  constructor(message: string, cancelled = false) {
    super(message);
    this.name = "ImagePrepareError";
    this.cancelled = cancelled;
  }
}

/**
 * 调起拍照或相册选图。
 *
 * @param sourceType 图片来源：camera 拍照 / album 相册
 * @returns 选中的图片文件；用户取消时抛出 cancelled 为 true 的 ImagePrepareError
 */
export function chooseImage(sourceType: "camera" | "album"): Promise<WechatMiniprogram.MediaFile> {
  return new Promise((resolve, reject) => {
    wx.chooseMedia({
      count: 1,
      mediaType: ["image"],
      sourceType: [sourceType],
      sizeType: ["compressed"],
      success: (res) => {
        const file = res.tempFiles && res.tempFiles[0];
        if (!file || !file.tempFilePath) {
          reject(new ImagePrepareError("没有选中图片"));
          return;
        }
        resolve(file);
      },
      fail: (err) => {
        const message = err && err.errMsg ? err.errMsg : "";
        if (message.indexOf("cancel") >= 0) {
          reject(new ImagePrepareError("已取消选择", true));
          return;
        }
        reject(new ImagePrepareError(message || "选择图片失败"));
      },
    });
  });
}

/**
 * 压缩图片并转成 base64。
 *
 * @param file 选中的图片文件
 * @param canvas 页面中 type="2d" 的画布节点
 * @returns 可直接提交给识别接口的图片数据
 * @throws ImagePrepareError 格式不支持、体积超限或读取失败时抛出
 */
export async function prepareImage(file: WechatMiniprogram.MediaFile, canvas: any): Promise<PreparedImage> {
  const source = file.tempFilePath;
  if (!isSupportedSource(source)) {
    throw new ImagePrepareError("仅支持 JPG、PNG、WebP 格式的图片");
  }
  if (typeof file.size === "number" && file.size > MAX_SOURCE_BYTES) {
    throw new ImagePrepareError("图片过大，请选择 20MB 以内的图片");
  }

  const image = await loadCanvasImage(canvas, source);
  const scale = Math.min(1, MAX_SIDE / Math.max(image.width, image.height));
  const width = Math.max(1, Math.round(image.width * scale));
  const height = Math.max(1, Math.round(image.height * scale));

  const context = canvas.getContext("2d");
  if (!context) {
    throw new ImagePrepareError("当前微信版本不支持图片处理，请升级后重试");
  }
  canvas.width = width;
  canvas.height = height;
  context.clearRect(0, 0, width, height);
  context.drawImage(image, 0, 0, width, height);

  let exported = { tempFilePath: "", size: 0 };
  for (const quality of QUALITY_STEPS) {
    exported = await exportCanvas(canvas, width, height, quality);
    if (exported.size <= MAX_BYTES || quality === QUALITY_STEPS[QUALITY_STEPS.length - 1]) {
      break;
    }
  }

  const base64 = readFileAsBase64(exported.tempFilePath);
  if (!base64) {
    throw new ImagePrepareError("图片读取失败，请换一张图片");
  }
  if (exported.size > MAX_BYTES || base64.length > MAX_BASE64_LENGTH) {
    throw new ImagePrepareError("图片过大，请换一张更清晰的图片");
  }

  return {
    base64,
    mimeType: "image/jpeg",
    tempFilePath: exported.tempFilePath,
    bytes: exported.size,
  };
}

/**
 * 把字节数格式化为便于阅读的体积文本。
 */
export function formatImageSize(bytes: number): string {
  if (bytes >= 1024 * 1024) {
    return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  }
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

function isSupportedSource(path: string): boolean {
  const lower = path.toLowerCase();
  return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp");
}

function loadCanvasImage(canvas: any, source: string): Promise<any> {
  return new Promise((resolve, reject) => {
    const image = canvas.createImage();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new ImagePrepareError("图片读取失败，请换一张图片"));
    image.src = source;
  });
}

function exportCanvas(
  canvas: any,
  width: number,
  height: number,
  quality: number,
): Promise<{ tempFilePath: string; size: number }> {
  return new Promise((resolve, reject) => {
    wx.canvasToTempFilePath({
      canvas,
      destWidth: width,
      destHeight: height,
      fileType: "jpg",
      quality,
      success: (res) => {
        let size = 0;
        try {
          const stats: any = wx.getFileSystemManager().statSync(res.tempFilePath);
          size = typeof stats?.size === "number" ? stats.size : 0;
        } catch (error) {
          size = 0;
        }
        resolve({ tempFilePath: res.tempFilePath, size });
      },
      fail: (err) => {
        reject(new ImagePrepareError((err && err.errMsg) || "图片处理失败，请重试"));
      },
    });
  });
}

function readFileAsBase64(path: string): string {
  try {
    const data = wx.getFileSystemManager().readFileSync(path, "base64");
    return typeof data === "string" ? data : "";
  } catch (error) {
    return "";
  }
}
