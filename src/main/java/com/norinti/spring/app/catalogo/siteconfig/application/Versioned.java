package com.norinti.spring.app.catalogo.siteconfig.application;

/** Un valor junto con su versión (control de concurrencia optimista; viaja como ETag). */
public record Versioned<T>(T value, long version) {
}
