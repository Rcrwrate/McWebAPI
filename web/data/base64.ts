
export function encodeBase64(data: string): string {
    const bytes = new TextEncoder().encode(data)
    let binary = ""
    const chunkSize = 0x2000
    for (let i = 0; i < bytes.length; i += chunkSize) {
        binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize))
    }
    return btoa(binary)
}


export function decodeBase64(base64: string): string {
    const binary = atob(base64)
    const bytes = Uint8Array.from(binary, c => c.charCodeAt(0))
    return new TextDecoder().decode(bytes)
}
