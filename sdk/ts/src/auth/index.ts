import { md5 } from "./md5";

/**
 * 统一鉴权接口
 *
 * 普通请求与 SSE 订阅都会直接使用返回的 Request，因此 URL / method / body / headers 的修改均会生效
 */
export interface AuthHandler {
    apply(request: Request): Request | Promise<Request>;
}

export interface AuthOptions {
    /** 写入的请求头名称，默认 `Authorization` */
    header?: string;
    /** 是否添加 `Bearer ` 前缀，默认 `false` */
    bearer?: boolean;
}

/**
 * 固定 token 鉴权（对应服务端 `TokenProvider`）
 *
 * @example
 * const client = new WebApiClient({ baseUrl: "...", auth: new StaticAuth("xxx") });
 */
export class StaticAuth implements AuthHandler {
    private readonly token: string;
    private readonly header: string;
    private readonly bearer: boolean;

    constructor(token: string, options: AuthOptions = {}) {
        this.token = token;
        this.header = options.header ?? "Authorization";
        this.bearer = options.bearer ?? false;
    }

    apply(request: Request): Request {
        if (!this.token) return request;
        request.headers.set(this.header, this.bearer ? `Bearer ${this.token}` : this.token);
        return request;
    }
}

/**
 * 每小时轮换的 MD5 token 鉴权（对应服务端 `MD5TokenProvider`）
 *
 * @param authToken 与服务端 `SecurityConfig.authToken` 一致
 *
 * @example
 * const client = new WebApiClient({ baseUrl: "...", auth: new MD5TokenAuth("xxx") });
 */
export class MD5TokenAuth implements AuthHandler {
    private readonly token: string;
    private readonly header: string;
    private readonly bearer: boolean;
    private cachedHour = -1;
    private cachedToken = "";

    constructor(token: string, options: AuthOptions = {}) {
        this.token = token;
        this.header = options.header ?? "Authorization";
        this.bearer = options.bearer ?? false;
    }

    apply(request: Request): Request {
        if (!this.token) return request;
        const hour = Math.floor(Date.now() / 3600000);
        if (hour !== this.cachedHour) {
            this.cachedHour = hour;
            this.cachedToken = md5(this.token + hour);
        }
        request.headers.set(this.header, this.bearer ? `Bearer ${this.cachedToken}` : this.cachedToken);
        return request;
    }
}
