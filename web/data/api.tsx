"use client"

import { MD5TokenAuth, StaticAuth, WebApiClient } from "@shirokasoke/webapi-sdk";
import { createContext, useCallback, useContext, useState } from "react";

/** localStorage 中的鉴权方式：md5 = MD5TokenAuth，token = StaticAuth */
export type AuthType = "md5" | "token"
export const AUTH_TYPE_KEY = "authType"
export const DEFAULT_AUTH_TYPE: AuthType = "md5"

/** 按用户选择的鉴权方式创建实例，未填写 token 时返回 undefined */
export function createAuth(type: string | null, token: string | null) {
    if (!token) return undefined
    return type === "token" ? new StaticAuth(token) : new MD5TokenAuth(token)
}

function createClient(): WebApiClient {
    const token = typeof window !== "undefined" ? localStorage.getItem("auth") : null;
    const type = typeof window !== "undefined" ? localStorage.getItem(AUTH_TYPE_KEY) : null;
    const client = new WebApiClient({
        baseUrl:
            typeof window !== "undefined"
                ? (localStorage.getItem("url") ?? "http://127.0.0.1:40002/")
                : "http://127.0.0.1:40002/",
        auth: createAuth(type, token),
        fetch: (input: RequestInfo | URL, init?: RequestInit) =>
            window.fetch(input, init),
    });
    // 禁用 SSE
    if (typeof window !== "undefined" && localStorage.getItem("noSSE") === "true") {
        client.SSE = false;
    }
    return client;
}

interface APIContextValue {
    api: WebApiClient;
    reset: () => void;
}

const APIContext = createContext<APIContextValue | null>(null);

export function APIProvider({ children }: { children: React.ReactNode }) {
    const [api, setApi] = useState<WebApiClient>(() => createClient());

    const reset = useCallback(() => {
        setApi(createClient());
    }, []);

    return (
        <APIContext.Provider value={{ api, reset }}>
            {children}
        </APIContext.Provider>
    );
}

export function useAPI() {
    const ctx = useContext(APIContext);
    // if (!ctx) {
    //     throw new Error("useAPI must be used within APIProvider");
    // }
    return ctx?.api;
}

export function useResetAPI() {
    const ctx = useContext(APIContext);
    if (!ctx) {
        throw new Error("useResetAPI must be used within APIProvider");
    }
    return ctx.reset;
}
