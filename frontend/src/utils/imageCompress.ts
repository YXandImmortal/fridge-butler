/**
 * 客户端图片压缩与 base64 编码。
 *
 * 图片只在浏览器内处理：体积达标时直接沿用原图，超限时按最大边长缩放并逐级降低质量重新编码，
 * 压缩结果随识别请求一次性提交，服务端不落盘。
 */

/** 支持提交的图片 MIME 类型 */
export const SUPPORTED_IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp']

/** 压缩后的最大边长（像素） */
const MAX_SIDE = 1280

/** 压缩后的目标体积上限（字节） */
const MAX_BYTES = 900 * 1024

/** 原始文件体积上限，超过直接拒绝，避免浏览器内存压力 */
const MAX_SOURCE_BYTES = 20 * 1024 * 1024

/** 编码质量梯度，体积仍超标时逐级降低 */
const QUALITY_STEPS = [0.85, 0.72, 0.6]

/** 准备好的图片数据 */
export interface PreparedImage {
    /** 不含 data URI 前缀的 base64 */
    base64: string
    /** 图片 MIME 类型 */
    mimeType: string
    /** 预览用 data URI */
    dataUrl: string
    /** 压缩后的体积（字节） */
    bytes: number
}

/** 图片处理失败，message 可直接展示给用户 */
export class ImagePrepareError extends Error {
    constructor(message: string) {
        super(message)
        this.name = 'ImagePrepareError'
    }
}

/**
 * 校验并压缩用户选择的图片。
 *
 * @param file 用户选择的文件
 * @returns 可直接提交给识别接口的图片数据
 * @throws ImagePrepareError 格式不支持、体积超限或读取失败时抛出
 */
export async function prepareImage(file: File): Promise<PreparedImage> {
    if (!file) {
        throw new ImagePrepareError('请选择一张图片')
    }
    if (!SUPPORTED_IMAGE_TYPES.includes(file.type)) {
        throw new ImagePrepareError('仅支持 JPG、PNG、WebP 格式的图片')
    }
    if (file.size > MAX_SOURCE_BYTES) {
        throw new ImagePrepareError('图片过大，请选择 20MB 以内的图片')
    }

    // 体积已经达标时沿用原图，避免二次压缩损失画质
    if (file.size <= MAX_BYTES) {
        const dataUrl = await readAsDataUrl(file)
        return {
            base64: stripDataUrlPrefix(dataUrl),
            mimeType: file.type,
            dataUrl,
            bytes: file.size
        }
    }

    const source = await loadImage(file)
    const scale = Math.min(1, MAX_SIDE / Math.max(source.width, source.height))
    const width = Math.max(1, Math.round(source.width * scale))
    const height = Math.max(1, Math.round(source.height * scale))

    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = height
    const context = canvas.getContext('2d')
    if (!context) {
        throw new ImagePrepareError('当前浏览器不支持图片处理')
    }
    context.drawImage(source, 0, 0, width, height)
    closeImage(source)

    for (const quality of QUALITY_STEPS) {
        const blob = await canvasToBlob(canvas, 'image/jpeg', quality)
        if (blob.size <= MAX_BYTES || quality === QUALITY_STEPS[QUALITY_STEPS.length - 1]) {
            const dataUrl = await readAsDataUrl(blob)
            return {
                base64: stripDataUrlPrefix(dataUrl),
                mimeType: 'image/jpeg',
                dataUrl,
                bytes: blob.size
            }
        }
    }

    throw new ImagePrepareError('图片过大，请换一张图片')
}

/**
 * 把字节数格式化为便于阅读的体积文本。
 */
export function formatImageSize(bytes: number): string {
    if (bytes >= 1024 * 1024) {
        return `${(bytes / 1024 / 1024).toFixed(1)} MB`
    }
    return `${Math.max(1, Math.round(bytes / 1024))} KB`
}

async function loadImage(file: File): Promise<ImageBitmap | HTMLImageElement> {
    if (typeof createImageBitmap === 'function') {
        try {
            // from-image 让浏览器按 EXIF 方向解码，避免手机照片旋转 90 度
            return await createImageBitmap(file, {imageOrientation: 'from-image'} as any)
        } catch {
            // 部分浏览器不支持该选项，回退到 Image 元素解码
        }
    }
    return await loadImageElement(file)
}

function loadImageElement(file: File): Promise<HTMLImageElement> {
    return new Promise((resolve, reject) => {
        const url = URL.createObjectURL(file)
        const image = new Image()
        image.onload = () => {
            URL.revokeObjectURL(url)
            resolve(image)
        }
        image.onerror = () => {
            URL.revokeObjectURL(url)
            reject(new ImagePrepareError('图片读取失败，请换一张图片'))
        }
        image.src = url
    })
}

function closeImage(image: ImageBitmap | HTMLImageElement): void {
    if ('close' in image && typeof image.close === 'function') {
        image.close()
    }
}

function canvasToBlob(canvas: HTMLCanvasElement, type: string, quality: number): Promise<Blob> {
    return new Promise((resolve, reject) => {
        canvas.toBlob((blob) => {
            if (blob) {
                resolve(blob)
            } else {
                reject(new ImagePrepareError('图片处理失败，请重试'))
            }
        }, type, quality)
    })
}

function readAsDataUrl(blob: Blob): Promise<string> {
    return new Promise((resolve, reject) => {
        const reader = new FileReader()
        reader.onload = () => resolve(String(reader.result || ''))
        reader.onerror = () => reject(new ImagePrepareError('图片读取失败，请换一张图片'))
        reader.readAsDataURL(blob)
    })
}

function stripDataUrlPrefix(dataUrl: string): string {
    const markerIndex = dataUrl.indexOf(';base64,')
    return markerIndex >= 0 ? dataUrl.slice(markerIndex + ';base64,'.length) : dataUrl
}
