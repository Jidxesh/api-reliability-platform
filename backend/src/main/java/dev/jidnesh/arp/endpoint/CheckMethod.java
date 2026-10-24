package dev.jidnesh.arp.endpoint;

/** HTTP methods a check may use. Checks never send a request body. */
public enum CheckMethod {
    GET,
    HEAD,
    POST,
    PUT,
    PATCH,
    DELETE,
    OPTIONS
}
