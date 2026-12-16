import {createVNode, render} from 'vue'
import MessageComponent from '@/components/ui/MessageComponent.vue'

interface MessageOptions {
    type?: string
    message: string
    duration?: number
}

interface MessageInstance {
    id: string
    container: HTMLDivElement
}

interface ShowMessage {
    (options: MessageOptions): void
    success: (message: string, duration?: number) => void
    error: (message: string, duration?: number) => void
    warning: (message: string, duration?: number) => void
    info: (message: string, duration?: number) => void
}

const messageContainer = document.createElement('div')
messageContainer.className = 'custom-message-container'
document.body.appendChild(messageContainer)

let messageInstances: MessageInstance[] = []
let messageId = 0

const showMessage: ShowMessage = ((options: MessageOptions) => {
    const {type = 'info', message, duration = 3000} = options

    const id = `message-${++messageId}`
    const instance = createVNode(MessageComponent, {
        id,
        type,
        message,
        duration,
        onClose: () => removeMessage(id)
    })

    const container = document.createElement('div')
    container.id = id
    messageContainer.appendChild(container)

    render(instance, container)
    messageInstances.push({id, container})

    setTimeout(() => removeMessage(id), duration)
}) as ShowMessage

function removeMessage(id: string): void {
    const index = messageInstances.findIndex((item: any) => item.id === id)
    if (index > -1) {
        const {container} = messageInstances[index]
        render(null, container)
        container.remove()
        messageInstances.splice(index, 1)
    }
}

showMessage.success = (message: any, duration: any) => showMessage({type: 'success', message, duration})
showMessage.error = (message: any, duration: any) => showMessage({type: 'error', message, duration})
showMessage.warning = (message: any, duration: any) => showMessage({type: 'warning', message, duration})
showMessage.info = (message: any, duration: any) => showMessage({type: 'info', message, duration})

export {showMessage}
export default showMessage
