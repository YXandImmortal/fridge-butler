import { defineConfig } from 'orval'

/**
 * 将包含连字符、下划线或空格的文本及驼峰字段统一拼接为小驼峰函数名。
 */
const toCamelCase = (value: string): string => {
    const words = value.split(/[^a-zA-Z0-9]+/).filter(Boolean)
    return words
        .map((word, index) => {
            const capitalized = word.charAt(0).toUpperCase() + word.slice(1)
            return index === 0
                ? capitalized.charAt(0).toLowerCase() + capitalized.slice(1)
                : capitalized
        })
        .join('')
}

export default defineConfig({
    fridgeButler: {
        input: './openapi/openapi.json',
        output: {
            mode: 'tags-split',
            target: './src/api/generated/api',
            schemas: {
                path: './src/api/generated/models.ts',
                mode: 'single',
            },
            client: 'axios-functions',
            httpClient: 'axios',
            clean: true,
            override: {
                mutator: {
                    path: './src/api/orval-mutator.ts',
                    name: 'orvalRequest',
                },
                /**
                 * 使用英文 @Tag 名 + operationId 组合为全局唯一的小驼峰函数名，
                 * 例如 admin-users + getUserList -> adminUsersGetUserList。
                 */
                operationName: (operation, route, verb) => {
                    const tag = operation.tags?.[0] ?? 'api'
                    const operationId = operation.operationId ?? verb + route
                    return toCamelCase(tag + ' ' + operationId)
                },
            },
        },
    },
})
