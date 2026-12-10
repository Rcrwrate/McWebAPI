/**
 * 纯 TypeScript 的 MD5 实现（字符串按 UTF-8 编码，输出小写十六进制）。
 *
 * SDK 需要同时运行在浏览器与 Node 中，而 Web Crypto 不支持 MD5，
 * 因此内置实现，避免引入额外依赖。
 */

const SHIFTS = [
    7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
    5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
    4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
    6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
];

/** K[i] = floor(abs(sin(i + 1)) * 2^32) */
const K = new Uint32Array(64);
for (let i = 0; i < 64; i++) {
    K[i] = Math.floor(Math.abs(Math.sin(i + 1)) * 0x100000000) >>> 0;
}

const HEX = "0123456789abcdef";

function utf8Encode(input: string): Uint8Array {
    const out: number[] = [];
    for (let i = 0; i < input.length; i++) {
        let code = input.charCodeAt(i);
        if (code >= 0xd800 && code <= 0xdbff) {
            // 高代理项：与后续低代理项组成一个码点，孤立时按 U+FFFD 处理
            const next = i + 1 < input.length ? input.charCodeAt(i + 1) : -1;
            if (next >= 0xdc00 && next <= 0xdfff) {
                code = 0x10000 + ((code - 0xd800) << 10) + (next - 0xdc00);
                i++;
            } else {
                code = 0xfffd;
            }
        } else if (code >= 0xdc00 && code <= 0xdfff) {
            code = 0xfffd;
        }

        if (code < 0x80) {
            out.push(code);
        } else if (code < 0x800) {
            out.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f));
        } else if (code < 0x10000) {
            out.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f));
        } else {
            out.push(
                0xf0 | (code >> 18),
                0x80 | ((code >> 12) & 0x3f),
                0x80 | ((code >> 6) & 0x3f),
                0x80 | (code & 0x3f),
            );
        }
    }
    return Uint8Array.from(out);
}

function md5Bytes(bytes: Uint8Array): string {
    const bitLength = bytes.length * 8;
    // 追加 0x80 与 64 位小端比特长度，并补齐到 64 字节的整数倍
    const padded = new Uint8Array((((bytes.length + 8) >>> 6) + 1) << 6);
    padded.set(bytes);
    padded[bytes.length] = 0x80;

    const view = new DataView(padded.buffer);
    view.setUint32(padded.length - 8, bitLength >>> 0, true);
    view.setUint32(padded.length - 4, Math.floor(bitLength / 0x100000000), true);

    let a0 = 0x67452301;
    let b0 = 0xefcdab89;
    let c0 = 0x98badcfe;
    let d0 = 0x10325476;

    const block = new Uint32Array(16);

    for (let offset = 0; offset < padded.length; offset += 64) {
        for (let j = 0; j < 16; j++) {
            block[j] = view.getUint32(offset + j * 4, true);
        }

        let a = a0;
        let b = b0;
        let c = c0;
        let d = d0;

        for (let i = 0; i < 64; i++) {
            let f: number;
            let g: number;
            if (i < 16) {
                f = (b & c) | (~b & d);
                g = i;
            } else if (i < 32) {
                f = (d & b) | (~d & c);
                g = (5 * i + 1) & 15;
            } else if (i < 48) {
                f = b ^ c ^ d;
                g = (3 * i + 5) & 15;
            } else {
                f = c ^ (b | ~d);
                g = (7 * i) & 15;
            }
            const sum = (a + f + K[i] + block[g]) | 0;
            const shifted = (sum << SHIFTS[i]) | (sum >>> (32 - SHIFTS[i]));
            const nextB = (b + shifted) | 0;
            a = d;
            d = c;
            c = b;
            b = nextB;
        }

        a0 = (a0 + a) | 0;
        b0 = (b0 + b) | 0;
        c0 = (c0 + c) | 0;
        d0 = (d0 + d) | 0;
    }

    const out = new Uint8Array(16);
    const outView = new DataView(out.buffer);
    outView.setUint32(0, a0, true);
    outView.setUint32(4, b0, true);
    outView.setUint32(8, c0, true);
    outView.setUint32(12, d0, true);

    let hex = "";
    for (let i = 0; i < out.length; i++) {
        hex += HEX[out[i] >>> 4] + HEX[out[i] & 0x0f];
    }
    return hex;
}

/**
 * 计算 MD5，返回 32 位小写十六进制字符串；字符串按 UTF-8 编码。
 */
export function md5(input: string | Uint8Array): string {
    return md5Bytes(typeof input === "string" ? utf8Encode(input) : input);
}
