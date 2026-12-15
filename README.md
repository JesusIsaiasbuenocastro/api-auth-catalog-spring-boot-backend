# api-auth-catalog-spring-boot-backend

API REST (Java 21 + Spring Boot) **multi-tenant** para Norinti: **autenticación con refresh token, administración de clientes y usuarios, y una configuración JSON por cliente** (la que alimenta su página pública y su panel), con imágenes en AWS S3. Monolito modular sobre PostgreSQL, pensado para Heroku.

> **Modelo:** cada **cliente de Norinti es un tenant**. Cada tenant guarda **un solo JSON** (`cfg`, `why`, `cats`, `items`) en PostgreSQL (`JSONB`). Solo se puede guardar con **sesión válida**, y el tenant **siempre sale del JWT**, nunca de lo que mande el front.

> ⚠️ **Estado de verificación (léelo primero).** No pude compilar con Maven (sin acceso a Maven Central). Sí verifiqué: sintaxis de las 84 clases Java con `javac`, que ninguna llamada entre mis propias clases quedara sin resolver, **las migraciones V1+V2+V3 y la sentencia de guardado con control de versión en un PostgreSQL 16 real**, y la lógica pura (sanitizado, hash, expresiones regulares) ejecutándola. Lo demás (arranque de Spring, Hibernate, S3, los tests) hay que correrlo. Ver [sección 13](#13-qué-falta-por-verificar-y-riesgos-conocidos).

---

## Índice

1. [Qué cambió en esta versión](#1-qué-cambió-en-esta-versión)
2. [Lo que encontré en tu versión "Corregido"](#2-lo-que-encontré-en-tu-versión-corregido)
3. [Arquitectura](#3-arquitectura)
4. [Configuración JSON por cliente](#4-configuración-json-por-cliente)
5. [Sesión y refresh token (cómo debe aplicarse)](#5-sesión-y-refresh-token-cómo-debe-aplicarse)
6. [Referencia de la API](#6-referencia-de-la-api)
7. [Manejo de errores](#7-manejo-de-errores)
8. [Seguridad](#8-seguridad)
9. [Ejecutar en local](#9-ejecutar-en-local)
10. [Logging](#10-logging)
11. [Monitoreo: opciones](#11-monitoreo-opciones)
12. [Desplegar en Heroku + configurar S3](#12-desplegar-en-heroku--configurar-s3)
13. [Qué falta por verificar y riesgos conocidos](#13-qué-falta-por-verificar-y-riesgos-conocidos)
14. [Opciones de arquitectura y siguientes pasos](#14-opciones-de-arquitectura-y-siguientes-pasos)

---

## 1. Qué cambió en esta versión

| Antes | Ahora |
|---|---|
| Catálogo relacional (`catalog_items`, `catalog_item_images`) con endpoints por producto | **Se reemplazó por una configuración JSON por cliente**: `GET/PUT /api/v1/site-config` guardan y recuperan todo el JSON de una vez |
| Access token de 60 min y sin forma de renovarlo | **Access token de 15 min + refresh token** con rotación, detección de robo y revocación (§5) |
| El JWT solo se validaba por firma y expiración | Además existe **`GET /auth/session`**, y **guardar la configuración revalida la sesión contra la base de datos** (usuario habilitado, mismo cliente, cliente activo) |
| Deshabilitar un usuario o suspender un cliente tardaba hasta 60 min en surtir efecto | Se **cierran sus sesiones al instante** (el access token vivo dura como máximo 15 min más, pero ya no puede renovarse ni guardar) |
| — | **Lectura pública** de la configuración por código de cliente (`/api/v1/public/sites/{code}`) para la página pública, sin login |
| Imágenes ligadas a cada producto | Las imágenes se suben a `sites/{tenantId}/` y **sus URLs se guardan dentro del JSON** (`heroImg`, `aboutImg`, `items[].imgs`) |

**Se quitó `cfg.pass`.** En el prototipo la contraseña del panel (`pass: 'admin123'`) viajaba y se guardaba en texto plano dentro de la configuración. Con login real por JWT ya no hace falta, y **guardarla dentro del JSON sería un agujero**: cualquier cosa que lea la configuración (incluida la lectura pública) la expondría. El modelo es tipado: cualquier campo no declarado, `pass` incluido, se descarta al guardar (hay una prueba que lo comprueba).

**Qué se conserva:** módulos `tenant`, `user`, `auth`, `storage`, `security`, `shared`; multi-tenant por columna `tenant_id`; roles `ADMIN`/`USER`; S3; logs y auditoría.

---

## 2. Lo que encontré en tu versión "Corregido"

Trabajé sobre tu zip. Tu `pom.xml` y el resto del código eran idénticos a los míos; solo cambiaste `SecurityConfig.java` y los YAML. Dos cambios eran **graves** y los revertí:

### 🔴 `SecurityConfig`: `POST /**` en `permitAll()`

Tu versión tenía `.requestMatchers(HttpMethod.POST, "/**").permitAll()` donde yo tenía `OPTIONS /**`. Eso hace **públicos todos los POST de la API**: crear usuarios, clientes, subir imágenes... Lo único que los frenaba era `@PreAuthorize` en cada método, y en los endpoints sin él (subir imágenes) el usuario llegaba como `null` y fallaba con un error 500 en vez de un 401. Es lo contrario de "validar la sesión es muy importante".

**Lo restauré** a `OPTIONS /**` (la petición *preflight* de CORS no lleva token y por eso debe permitirse). Si lo habías cambiado porque el navegador te daba un error al llamar a la API desde el front, la causa casi seguro era CORS, no la autorización: revisa que tu origen (p. ej. `http://localhost:5174`) esté en `CORS_ALLOWED_ORIGINS`. Ya lo agregué a `application-local.yaml`.

### 🔴 `application.yaml` con la configuración local y `Procfile` en `prod`

Tu `application.yaml` pasó a ser la config **local** (con el secreto JWT de desarrollo, registro abierto y la contraseña `Admin12345!`) y la de producción quedó en `application-heroku.yaml`. Pero tu `Procfile` sigue arrancando con `-Dspring.profiles.active=prod`, no `heroku`. En Heroku habría arrancado con la base `localhost`, **un secreto JWT público (cualquiera podría fabricar tokens de admin)**, el registro abierto y una contraseña de admin conocida.

**Lo restauré** a: `application.yaml` = base segura de producción (sin secretos ni valores por defecto inseguros; si falta una variable, la app no arranca) + `application-local.yaml` = desarrollo. Eliminé `application-heroku.yaml`. Para correr en local, activa el perfil `local` (ver §9).

> El secreto JWT de `application-local.yaml` es **solo de desarrollo**. En producción siempre `JWT_SECRET` por variable de entorno.

---

## 3. Arquitectura

```mermaid
flowchart LR
    FE[Panel + páginas públicas<br/>en Heroku] -->|HTTPS| SEC

    subgraph Monolito[Servicio Spring Boot]
        SEC[security<br/>JWT · roles · CORS]
        AUTH[auth<br/>login · refresh · sesión]
        TEN[tenant<br/>clientes]
        USER[user<br/>usuarios]
        SITE[siteconfig<br/>JSON por cliente]
        STO[storage<br/>S3]
        SEC --> AUTH
        SEC --> SITE
        AUTH --> USER
        AUTH --> TEN
        USER --> TEN
        SITE --> USER
        SITE --> TEN
        SITE --> STO
    end

    TEN --> PG[(PostgreSQL)]
    USER --> PG
    AUTH --> PG
    SITE --> PG
    STO --> S3[(AWS S3)]
```

**Reglas de dependencia:** `security` y `shared` no dependen de ningún módulo; nadie depende de `auth` (por eso la interfaz `SessionRevoker` vive en `security`: `user` y `tenant` piden "cierra las sesiones" sin conocer a `auth`, que es quien la implementa).

```
com.norinti.spring.app.catalogo
├── shared/       excepciones, logging, PageResponse, Clock
├── security/     SecurityConfig, JwtService, filtro JWT, Role, AuthenticatedUser, SessionRevoker
├── tenant/       clientes (alta, renombrar, suspender)
├── user/         usuarios + SessionService (valida la sesión contra la BD)
├── auth/         login, refresh, logout, /session + RefreshTokenService
├── siteconfig/   JSON por cliente: API, validación, repositorio JDBC (JSONB), lectura pública, imágenes
└── storage/      ImageStorage (S3), validación de imágenes por contenido
```

### Modelo de datos

| Tabla | Para qué |
|---|---|
| `tenants` | Un registro por cliente: `code` (slug único), `name`, `enabled` (suspender) |
| `users` | Cada usuario pertenece a un tenant (`tenant_id`) |
| **`tenant_site_config`** | **Una fila por cliente**: `config JSONB`, `version` (control de concurrencia), `updated_by`, `updated_at` |
| **`refresh_tokens`** | Solo el **hash** de cada refresh token, su familia, expiración y si fue revocado |
| `catalog_items`, `catalog_item_images` | **Ya no se usan.** No se borran solos; script opcional en `db/optional/drop_legacy_catalog.sql` |

Migraciones con Flyway: `V1` (esquema inicial), `V2` (multi-tenant), `V3` (configuración JSON y refresh tokens).

---

## 4. Configuración JSON por cliente

### El formato

El mismo que usa tu front (ejemplo completo en `docs/ejemplo-site-config.json`):

```json
{
  "cfg":   { "name": "", "tag": "", "wa": "", "ig": "", "fb": "", "tt": "",
             "owner": "", "ownerBio": "", "heroImg": "", "aboutImg": "" },
  "why":   [ { "e": "💛", "t": "Atención personalizada" } ],
  "cats":  [ { "id": "graduacion", "name": "Graduación", "emoji": "🎓" } ],
  "items": [ { "id": "a1", "cat": "graduacion", "name": "Arco de globos", "desc": "…",
               "price": 1800, "active": true, "imgs": ["https://…/foto.jpg"] } ]
}
```

### Por qué es tipado (y no "cualquier JSON")

Guardar JSON libre sería lo más flexible, pero permitiría JSON gigantes, anidados sin límite, URLs `javascript:` y campos que nadie revisó. El JSON se mapea a un modelo (`SiteConfigDto`) con validaciones; **solo lo declarado se guarda**. Para agregar un campo nuevo (por ejemplo `cfg.horario`): añádelo al `record` correspondiente con su validación y listo; no hay migración de base de datos porque la columna es JSONB.

### Reglas de validación

| Campo | Regla |
|---|---|
| `cfg.name` | Obligatorio, máx. 120 |
| `cfg.wa` | Vacío o solo dígitos con código de país (8 a 15): `526670000000` |
| `cfg.ig / fb / tt`, `heroImg`, `aboutImg`, `items[].imgs[]` | Vacío o URL `http(s)://…` (se rechazan `javascript:`, `data:` y similares) |
| `why` / `cats` / `items` | Máx. 10 / 50 / 500 elementos; `imgs` máx. 10 por producto |
| `cats[].id` | Slug: minúsculas, números y guiones (máx. 40), **único** |
| `items[].id` | Letras, números, `-`, `_` (máx. 40), **único** |
| `items[].cat` | **Debe existir** en `cats` |
| `items[].price` | Obligatorio, ≥ 0, máx. 2 decimales (se guarda con 2) |
| Todo el JSON | Máx. 256 KB (`SITE_CONFIG_MAX_BYTES`) |

Además se **eliminan caracteres de control** (PostgreSQL JSONB rechaza `\u0000`; lo comprobé) y se recortan espacios.

### Guardar y recuperar

- **`GET /api/v1/site-config`** (con sesión): devuelve el JSON completo (incluye productos inactivos) y la **versión** en el header `ETag`. Si el cliente aún no guardó nada, devuelve una plantilla vacía con su nombre y `ETag: "0"`.
- **`PUT /api/v1/site-config`** (con sesión): reemplaza todo. **Antes de tocar nada revalida la sesión contra la base de datos** (§5.4).
- **Control de concurrencia (opcional pero recomendado):** envía `If-Match: <versión del ETag>`. Si otra persona (u otra pestaña) guardó mientras editabas, responde `409 CONFIG_VERSION_CONFLICT` en vez de pisar sus cambios. Sin `If-Match`, gana el último en guardar. La verificación es **atómica** (una sola sentencia SQL), probada en PostgreSQL real.
- **`GET /api/v1/public/sites/{tenantCode}`** (sin sesión): lo que necesita la página pública. **Solo productos activos**, solo clientes habilitados, con caché de 60 s.

```bash
# guardar (usa el ETag que recibiste en el GET)
curl -X PUT localhost:8080/api/v1/site-config \
  -H "Authorization: Bearer $TOKEN" -H "If-Match: 3" -H 'Content-Type: application/json' \
  --data @docs/ejemplo-site-config.json

# página pública
curl localhost:8080/api/v1/public/sites/decolors-party
```

### Imágenes

1. `POST /api/v1/site-config/images` (multipart, campo `file`; JPEG/PNG/WEBP, máx. 5 MB, tipo verificado por contenido) → sube a S3 en `sites/{tenantId}/{uuid}.ext` y devuelve `{ file, path, url }`.
2. **Guarda `url` en el JSON** (`heroImg`, `aboutImg` o `items[].imgs[]`).
3. Esa URL es **estable** (`/api/v1/public/media/{tenantId}/{uuid}.jpg`) y redirige (302) a una URL firmada de S3 al abrirse. Así el bucket sigue siendo **privado** y el JSON no guarda enlaces que caduquen.
4. Al quitar una imagen del JSON, bórrala con `DELETE /api/v1/site-config/images/{file}` (solo puede borrar las de su propio cliente).

> No pegues imágenes en base64 dentro del JSON (como hacía el prototipo en el navegador): se rechazan y el tope de 256 KB se agotaría con una foto.

---

## 5. Sesión y refresh token (cómo debe aplicarse)

### 5.1 La idea

Un solo token de larga vida es peligroso (si lo roban, sirve por horas o días) y uno de vida corta obliga a iniciar sesión cada pocos minutos. La solución estándar son **dos tokens**:

| | Access token | Refresh token |
|---|---|---|
| Qué es | JWT firmado | Cadena aleatoria opaca (256 bits) |
| Vida | **15 min** | **14 días** (se renueva en cada uso), con tope absoluto de **30 días** |
| Para qué | Va en **cada** petición: `Authorization: Bearer …` | **Solo** para pedir un access token nuevo |
| Dónde viaja | Todas las rutas | Solo a `/auth/refresh` y `/auth/logout` |
| En la BD | No se guarda | **Solo su hash SHA-256** (si la BD se filtra, no sirve para entrar) |

### 5.2 Flujo

```mermaid
sequenceDiagram
    participant F as Front
    participant A as API
    participant DB as PostgreSQL

    F->>A: POST /auth/login (usuario y contraseña)
    A->>DB: guarda hash del refresh token (familia nueva)
    A-->>F: token (15 min) + refreshToken (14 días)

    F->>A: PUT /site-config  (Bearer token)
    A-->>F: 200

    Note over F,A: pasan 15 minutos: el access token expira
    F->>A: PUT /site-config  (Bearer token vencido)
    A-->>F: 401 UNAUTHORIZED
    F->>A: POST /auth/refresh (refreshToken)
    A->>DB: marca el viejo como usado, guarda el nuevo (misma familia)
    A-->>F: token NUEVO + refreshToken NUEVO
    F->>A: PUT /site-config  (reintento con el token nuevo)
    A-->>F: 200
```

### 5.3 Rotación y detección de robo

Cada `/auth/refresh` **consume** el refresh token y entrega uno nuevo de la misma **familia** (= esa sesión). Si llega un token **ya consumido**:

| Situación | Qué hace el servidor |
|---|---|
| Se usó hace **menos de 10 s** (`REFRESH_REUSE_GRACE_SECONDS`) | `409 REFRESH_IN_PROGRESS`: fue una carrera legítima (dos pestañas). **No castiga**; el front debe usar el token más reciente |
| Se usó hace **más de 10 s** | **Posible robo.** Revoca **toda la familia** (la sesión del ladrón y la tuya) → `401 REFRESH_TOKEN_REUSED`. El usuario inicia sesión otra vez |

Esto es lo que hace seguro al refresh token aunque se lo roben: o lo usa el ladrón primero y tu siguiente refresh lo delata, o lo usas tú primero y el del ladrón falla. El consumo es **atómico** (`UPDATE … WHERE revoked_at IS NULL`): de dos peticiones simultáneas solo una gana.

El tope absoluto (`REFRESH_MAX_LIFETIME_DAYS`, 30) obliga a reautenticarse aunque la sesión se use a diario.

### 5.4 Qué cierra las sesiones

| Evento | Efecto |
|---|---|
| Un ADMIN **deshabilita** a un usuario (`DELETE /users/{id}` o `enabled=false`) | Se revocan **todos** sus refresh tokens al instante |
| Un ADMIN cambia su **rol**, **contraseña** o lo **mueve de cliente** | Igual: tiene que volver a entrar con los datos nuevos |
| Un ADMIN **suspende un cliente** (`PATCH /tenants/{id}` `enabled=false`) | Se revocan los tokens de **todos** los usuarios de ese cliente |
| `POST /auth/logout` | Cierra esa sesión (ese dispositivo) |
| `POST /auth/logout-all` | Cierra todas las sesiones del usuario |
| Reutilización de un refresh token | Cierra esa sesión completa (§5.3) |

**Lo que NO cierra al instante:** el *access token* que ya está en circulación sigue siendo válido hasta 15 min (es un JWT sin consulta a la BD). Por eso las **operaciones sensibles** (guardar la configuración, subir o borrar imágenes) y `GET /auth/session` **revalidan contra la base de datos** en cada llamada: un usuario deshabilitado, movido de cliente, o de un cliente suspendido, ya **no puede guardar** aunque su token siga vigente. Así el riesgo real de la ventana de 15 min es casi solo de **lectura**.

### 5.5 `GET /auth/session`: validar el tenant con el JWT

```http
GET /api/v1/auth/session
Authorization: Bearer <access token>
```

Valida la firma/expiración del JWT **y** comprueba en la base de datos que el usuario siga existiendo y habilitado, que siga en el mismo cliente del token y que el cliente no esté suspendido. Responde `{ valid: true, user, tenant }` o:

| Código | HTTP | Significado | Qué hace el front |
|---|---|---|---|
| `UNAUTHORIZED` | 401 | Sin token / firma inválida / **expirado** | Intentar `/auth/refresh` |
| `SESSION_INVALID` | 401 | El usuario ya no existe o fue deshabilitado | Cerrar sesión |
| `SESSION_STALE` | 401 | Lo movieron de cliente: el token apunta al anterior | Cerrar sesión y entrar de nuevo |
| `TENANT_DISABLED` | 403 | Cliente suspendido | Mostrar aviso y cerrar sesión |

Úsalo **al abrir el panel**: te dice si la sesión sigue viva y te entrega usuario y cliente vigentes.

### 5.6 Cómo integrarlo en el front

Reglas: (1) el access token va **en memoria**; (2) ante un `401`, **un solo** refresh compartido ("single-flight") y se reintenta la petición **una vez**; (3) si el refresh falla, se cierra la sesión; (4) con varias pestañas, **leer siempre el refresh token más reciente** antes de usarlo.

```javascript
const API = 'https://tu-api.herokuapp.com';
let accessToken = null;
let refreshing = null;                                  // promesa compartida

const getRT = () => localStorage.getItem('rt');
const setSession = (s) => { accessToken = s.token; localStorage.setItem('rt', s.refreshToken); };
const logout = () => { accessToken = null; localStorage.removeItem('rt'); /* ir a login */ };

export async function login(username, password) {
  const r = await fetch(`${API}/api/v1/auth/login`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }) });
  if (!r.ok) throw await r.json();
  const s = await r.json(); setSession(s); return s;
}

async function refresh(attempt = 0) {
  const r = await fetch(`${API}/api/v1/auth/refresh`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken: getRT() }) });          // siempre el MÁS reciente
  if (r.status === 409 && attempt < 2) {                          // otra pestaña acaba de refrescar
    await new Promise(res => setTimeout(res, 300));
    return refresh(attempt + 1);                                  // releerá el token nuevo de localStorage
  }
  if (!r.ok) throw await r.json();
  const s = await r.json(); setSession(s); return s;
}

export async function api(path, opts = {}, retried = false) {
  const res = await fetch(API + path, { ...opts,
    headers: { ...opts.headers, Authorization: `Bearer ${accessToken}` } });
  if (res.status === 401 && !retried && getRT()) {
    try { refreshing ??= refresh().finally(() => { refreshing = null; }); await refreshing; }
    catch { logout(); throw new Error('Sesión expirada'); }
    return api(path, opts, true);                                 // reintento ÚNICO
  }
  return res;
}

// Al abrir el panel: ¿la sesión sigue viva? (si hay refresh token, el primer 401 lo renueva solo)
export async function restoreSession() {
  const res = await api('/api/v1/auth/session');
  return res.ok ? res.json() : (logout(), null);
}

// Guardar la configuración con control de concurrencia
export async function saveConfig(config, version) {
  return api('/api/v1/site-config', { method: 'PUT',
    headers: { 'Content-Type': 'application/json', 'If-Match': String(version) },
    body: JSON.stringify(config) });                              // 409 CONFIG_VERSION_CONFLICT => recargar
}
```

**¿Dónde guardar el refresh token en el front?**

| Opción | Pros | Contras |
|---|---|---|
| `localStorage` (arriba) | Simple; funciona con tus dominios `*.herokuapp.com` | Un ataque XSS podría leerlo. Se mitiga con la **rotación + detección de robo**, el access token de 15 min y escapando todo texto (React lo hace) |
| Cookie `HttpOnly; Secure` | El JavaScript no puede leerla: lo más seguro | Con front y API en dominios distintos de `herokuapp.com` son *cross-site* y Safari/Firefox bloquean esas cookies. Funciona bien si pones **dominio propio** (`app.norinti.com` y `api.norinti.com`) |

Hoy el servidor entrega el refresh token **en el cuerpo JSON** (funciona en cualquier arquitectura). Cuando tengas dominio propio conviene migrar a cookie `HttpOnly` (cambio acotado en `AuthController`; está en los siguientes pasos).

---

## 6. Referencia de la API

Base: `/api/v1`. Errores: ver [§7](#7-manejo-de-errores).

### Autenticación

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/auth/login` | Público | `{token, tokenType, expiresInSeconds, refreshToken, refreshExpiresInSeconds, user, tenant}` |
| POST | `/auth/refresh` | Público | `{refreshToken}` → sesión nueva (misma forma que el login). Rota el refresh token |
| POST | `/auth/logout` | Público | `{refreshToken}` → cierra esa sesión. Siempre `204` |
| POST | `/auth/logout-all` | Sesión | Cierra todas las sesiones del usuario. `204` |
| GET | `/auth/session` | Sesión | Valida JWT + usuario + cliente contra la BD (§5.5) |
| POST | `/auth/register` | Público* | *Desactivado por defecto (`REGISTRATION_ENABLED`). Si se activa, crea un cliente nuevo y su primer usuario. Pide `businessName` |

`refresh` y `logout` son públicos **a propósito**: se usan cuando el access token ya venció.

### Configuración del sitio

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/site-config` | Sesión | JSON completo del **cliente del token** + `ETag` (versión) |
| PUT | `/site-config` | Sesión | Reemplaza el JSON. `If-Match` opcional. Revalida la sesión en la BD |
| POST | `/site-config/images` | Sesión | Sube una imagen (multipart `file`) → `{file, path, url}` |
| DELETE | `/site-config/images/{file}` | Sesión | Borra una imagen del propio cliente. `204` |
| GET | `/public/sites/{tenantCode}` | **Público** | Configuración publicada (solo productos activos) |
| GET | `/public/media/{tenantId}/{file}` | **Público** | Redirige a la imagen (URL firmada de S3) |

### Clientes (tenants)

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/tenants/current` | Cualquiera | El cliente del usuario autenticado |
| GET | `/tenants`, `/tenants/{id}` | **ADMIN** | Listado / detalle |
| POST | `/tenants` | **ADMIN** | `{"code":"decolors-party","name":"Decolors Party"}` |
| PATCH | `/tenants/{id}` | **ADMIN** | Renombrar o suspender (`enabled:false` cierra las sesiones de todo el cliente) |

### Usuarios

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| GET | `/users/me` | Cualquiera | Perfil propio |
| GET | `/users?tenantId=&page=&size=` | **ADMIN** | Listado, con filtro por cliente |
| GET | `/users/{id}` | **ADMIN** | Detalle |
| POST | `/users` | **ADMIN** | Alta en un cliente (`tenantId` obligatorio) |
| PATCH | `/users/{id}` | **ADMIN** | `email, fullName, tenantId, role, enabled, password`. Cambios sensibles cierran sus sesiones |
| DELETE | `/users/{id}` | **ADMIN** | Baja lógica (`enabled=false`) + cierra sus sesiones |

**Alta de un cliente nuevo** (lo hace un ADMIN de Norinti):

```bash
curl -X POST localhost:8080/api/v1/tenants -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' -d '{"code":"decolors-party","name":"Decolors Party"}'
# -> {"id": 2, "code": "decolors-party", ...}

curl -X POST localhost:8080/api/v1/users -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"username":"decolors","password":"Secreta123","email":"hola@decolors.com","tenantId":2}'
```

### Operación

| Ruta | Acceso |
|---|---|
| `/actuator/health`, `/actuator/info` | Público |
| `/actuator/metrics`, `/actuator/prometheus` | Solo ADMIN |

---

## 7. Manejo de errores

Todas las respuestas de error tienen el mismo formato (RFC 9457) con un `code` **estable**: el front debe basarse en `code`, no en el texto.

```json
{ "type": "about:blank", "title": "Conflict", "status": 409,
  "detail": "La configuración cambió desde que la cargaste…", "code": "CONFIG_VERSION_CONFLICT",
  "timestamp": "2026-11-27T18:20:11Z", "path": "/api/v1/site-config", "requestId": "3f1c…" }
```

| HTTP | `code` | Cuándo |
|---|---|---|
| 400 | `VALIDATION_ERROR` (con `errors` por campo), `INVALID_SITE_CONFIG`, `INVALID_IF_MATCH`, `MALFORMED_BODY`, `INVALID_FILE` | Entrada inválida |
| 401 | `UNAUTHORIZED` | Sin token, token inválido o **expirado** → probar `/auth/refresh` |
| 401 | `SESSION_INVALID`, `SESSION_STALE` | La sesión ya no es cierta en la BD → cerrar sesión |
| 401 | `INVALID_CREDENTIALS`, `INVALID_REFRESH_TOKEN`, `REFRESH_TOKEN_EXPIRED`, `REFRESH_TOKEN_REUSED` | Login / refresh fallidos → volver a iniciar sesión |
| 403 | `FORBIDDEN`, `ACCOUNT_DISABLED`, `TENANT_DISABLED`, `REGISTRATION_DISABLED` | Sin permiso / cuenta o cliente suspendido |
| 404 | `NOT_FOUND` | Inexistente **o de otro cliente** |
| 409 | `REFRESH_IN_PROGRESS` | Otra pestaña acaba de refrescar: reintentar con el token más reciente |
| 409 | `CONFIG_VERSION_CONFLICT`, `USERNAME_TAKEN`, `EMAIL_TAKEN`, `TENANT_CODE_TAKEN`, `DATA_CONFLICT` | Conflictos |
| 413 | `FILE_TOO_LARGE`, `CONFIG_TOO_LARGE` | Imagen > 5 MB / JSON > 256 KB |
| 415 | `UNSUPPORTED_FILE_TYPE` | No es JPEG/PNG/WEBP |
| 422 | `SELF_DEMOTION`, `SELF_DISABLE`, `TENANT_DISABLED` | Regla de negocio |
| 502 | `STORAGE_ERROR` | Falla S3 |

---

## 8. Seguridad

- **El tenant sale del JWT firmado**, nunca de la URL, el body ni un header. `site-config` no tiene parámetro de cliente: un usuario solo puede leer y escribir **el suyo**. Las claves de S3 se arman con el tenant del token (`sites/{tenantId}/…`), así que tampoco puede borrar imágenes ajenas.
- **Toda escritura revalida la sesión en la BD** (`SessionService`): usuario habilitado, mismo cliente que el token, cliente activo.
- **Refresh tokens:** opacos, de 256 bits, solo se guarda su hash, rotación en cada uso, detección de reutilización, tope absoluto de sesión, revocación al deshabilitar/cambiar permisos/suspender.
- **JWT de 15 min.** La app no arranca si `JWT_SECRET` falta o mide menos de 32 bytes. Si el secreto cambia, todos los access tokens se invalidan (los refresh tokens siguen válidos y emiten tokens con el secreto nuevo).
- **Rutas públicas mínimas:** `login`, `register` (apagado), `refresh`, `logout` y `GET /public/**`. Todo lo demás exige JWT (`anyRequest().authenticated()`).
- **CORS:** solo los orígenes de `CORS_ALLOWED_ORIGINS` para la API; `/public/**` admite cualquier origen pero **solo lectura y sin credenciales** (la página pública de cada cliente vive en su dominio).
- **Contenido del JSON:** modelo tipado, URLs solo `http(s)`, longitudes máximas, sin caracteres de control, `pass` descartado. El front **debe escapar** todo texto al pintarlo (React lo hace; evita `dangerouslySetInnerHTML`).
- **Imágenes:** tipo verificado por contenido, 5 MB, nombre generado por el servidor (`uuid.ext`), validado con expresión regular en cada ruta (sin *path traversal*), bucket privado.
- **Contraseñas** con BCrypt; el login no revela si el usuario existe.
- **Límites conocidos:** no hay *rate limiting* en `/auth/login`, `/auth/refresh` ni en los endpoints públicos; ver siguientes pasos.

---

## 9. Ejecutar en local

Requisitos: **Java 21**, **Docker**.

```bash
docker compose up -d          # PostgreSQL + MinIO (S3 local) con el bucket "catalogo-dev"
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

- En tu IDE/VS Code activa el perfil con la variable de entorno `SPRING_PROFILES_ACTIVE=local`.
- API: `http://localhost:8080` · MinIO: `http://localhost:9001` (`minioadmin`/`minioadmin`).
- Admin local: **`admin` / `Admin12345!`** (en el tenant interno `norinti`).
- Si ya tenías la base de una versión anterior, **Flyway aplica V3 automáticamente**. Si prefieres empezar limpio: `docker compose down -v && docker compose up -d`.
- Tests unitarios: `./mvnw test` (no requieren BD ni AWS).

Prueba rápida del flujo completo:

```bash
# login → guarda tokens
R=$(curl -s -X POST localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"Admin12345!"}')
TOKEN=$(echo "$R" | python3 -c 'import sys,json;print(json.load(sys.stdin)["token"])')
RT=$(echo "$R"    | python3 -c 'import sys,json;print(json.load(sys.stdin)["refreshToken"])')

curl -s localhost:8080/api/v1/auth/session -H "Authorization: Bearer $TOKEN"        # ¿sesión viva?
curl -s -i localhost:8080/api/v1/site-config -H "Authorization: Bearer $TOKEN"      # mira el ETag
curl -s -X PUT localhost:8080/api/v1/site-config -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' --data @docs/ejemplo-site-config.json          # guardar
curl -s -X POST localhost:8080/api/v1/auth/refresh -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$RT\"}"                                                    # rotar
curl -s -X POST localhost:8080/api/v1/auth/refresh -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$RT\"}"                                                    # reusar el viejo: 409 (gracia) y luego 401
```

---

## 10. Logging

- **Access-log** (`http.access`): una línea por petición: `GET /api/v1/catalog/items -> 200 (23 ms)`. Los health-checks se omiten.
- **Correlación**: `RequestLoggingFilter` toma el `X-Request-Id` que inyecta el router de Heroku (o genera uno), lo pone en el MDC y lo devuelve en la respuesta. Tras autenticarse, también se agregan `userId` y `tenantId`. Todas las líneas de esa petición llevan los tres, así que puedes filtrar en tus logs todo lo ocurrido para un cliente concreto.
- **Auditoría** (logger `audit`): creación, edición y baja de usuarios con quién lo hizo, p. ej. `audit event=user.updated target=5 actor=1 role=ADMIN enabled=true passwordChanged=true`. Fácil de filtrar y alertar en tu agregador de logs.
- **Formato**: texto con `[rid=…] [tid=…] [uid=…]` en local; **JSON** en producción (`application-prod.yaml`, activado por el `Procfile`), con el MDC como campos indexables.
- **Eventos de auditoría** (logger `audit`) útiles para alertas: `site_config.saved` (quién guardó la configuración de qué cliente), `refresh.reuse_detected` (posible robo de sesión), `sessions.revoked`, `tenant.created/updated`, `user.created/updated/disabled`.
- **Niveles**: 4xx = `WARN` sin stacktrace (error del cliente); 5xx = `ERROR` con stacktrace.
- **Dónde se ven**: Heroku captura stdout → `heroku logs --tail -a <app>`. Para retención/búsqueda, ver opciones abajo.

---

## 11. Monitoreo: opciones

Ya incluido: **Spring Boot Actuator** con `/actuator/health` (público, sin detalles), `/actuator/metrics` y `/actuator/prometheus` (solo ADMIN) y etiqueta `application` en todas las métricas.

> En Heroku solo hay un puerto público (`$PORT`), así que Actuator comparte puerto con la API; por eso los endpoints sensibles exigen JWT de admin.

### Logs

| Opción | Esfuerzo | Costo | Cuándo elegirla |
|---|---|---|---|
| `heroku logs --tail` | Ninguno | Gratis | Solo depuración (retención corta, sin búsqueda) |
| **Log drain** a Papertrail / Better Stack / Datadog | Bajo (add-on o `heroku drains:add`) | Plan gratuito o de pago bajo | **Recomendada para empezar**: búsqueda por `requestId`, alertas simples |
| Grafana Loki / ELK | Medio-alto | Infra propia | Si ya operas esa pila |

### Métricas y alertas

| Opción | Esfuerzo | Notas |
|---|---|---|
| **Heroku Metrics** (dynos Standard o superior) | Ninguno | Throughput, tiempos de respuesta, memoria, 5xx a nivel router. Buen punto de partida |
| **Grafana Cloud** (Prometheus/Alloy) | Medio | Aprovecha `/actuator/prometheus`; requiere un agente que haga *scrape* con autenticación |
| **New Relic / Datadog** (agente APM) | Bajo-medio | Trazas, métricas JVM y de BD sin tocar código; costo por host |
| **OpenTelemetry** (Micrometer Tracing → OTLP) | Medio | Estándar neutral; trazas distribuidas cuando haya varios servicios |

### Errores y disponibilidad

| Opción | Notas |
|---|---|
| **Sentry** | Captura excepciones 5xx con contexto; muy rápido de integrar |
| **UptimeRobot / Better Uptime** | Pingea `/actuator/health` y avisa por correo/Slack si cae |

**Recomendación para este proyecto:** Heroku Metrics + log drain a Better Stack o Papertrail + UptimeRobot sobre `/actuator/health` + Sentry. Es barato, se configura en una tarde y cubre "¿está arriba?", "¿qué falló?" y "¿está lento?". Escala a Grafana/OpenTelemetry cuando haya más de un servicio.

Alertas mínimas sugeridas: health caído > 2 min; 5xx > 1 % durante 5 min; p95 de latencia > 1.5 s; errores `STORAGE_ERROR` (S3); picos de `INVALID_CREDENTIALS` (posible fuerza bruta); **cualquier** evento `refresh.reuse_detected` (posible robo de sesión); picos de `REFRESH_TOKEN_REUSED` o `SESSION_INVALID`.

---

## 12. Desplegar en Heroku + configurar S3

### 12.1 Bucket S3 y usuario IAM

1. Crea un bucket (p. ej. `norinti-catalogo-prod`) con **Block all public access = activado**.
2. Crea un usuario IAM **solo para esta app** con esta política mínima (cambia el nombre del bucket):

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Action": ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"],
    "Resource": "arn:aws:s3:::norinti-catalogo-prod/sites/*"
  }]
}
```

3. Genera su Access Key. (Heroku no tiene roles IAM, por eso se usan llaves; rótalas periódicamente.)

No necesitas configurar CORS en el bucket: el navegador nunca sube directo a S3, solo **ve** imágenes por URL firmada (un `<img>` no requiere CORS).

### 12.2 Heroku

```bash
heroku create norinti-catalogo-api
heroku addons:create heroku-postgresql:essential-0 -a norinti-catalogo-api   # confirma el plan y costo vigentes

heroku config:set -a norinti-catalogo-api \
  JWT_SECRET="$(openssl rand -base64 48)" \
  S3_BUCKET=norinti-catalogo-prod AWS_REGION=us-east-1 \
  AWS_ACCESS_KEY_ID=… AWS_SECRET_ACCESS_KEY=… \
  CORS_ALLOWED_ORIGINS=https://norinti-front.herokuapp.com \
  ADMIN_USERNAME=admin ADMIN_PASSWORD='…' ADMIN_EMAIL=tu@correo.com

git push heroku master        # Heroku compila con Maven y arranca según el Procfile
heroku logs --tail -a norinti-catalogo-api
```

Notas:

- El buildpack Java expone `JDBC_DATABASE_URL` automáticamente cuando hay Heroku Postgres (con usuario, password y `sslmode=require`). Verifica con `heroku run env -a <app> | grep JDBC`.
- Flyway crea el esquema (V1 a V3) en el primer arranque. El admin inicial se crea dentro del tenant interno `norinti` (`ADMIN_TENANT_CODE` / `ADMIN_TENANT_NAME` si quieres otro nombre).
- `REGISTRATION_ENABLED` queda en `false` (recomendado): tú das de alta a cada cliente con `POST /tenants` y `POST /users`.
- **El `Procfile` activa el perfil `prod`** (`-Dspring.profiles.active=prod`): no lo cambies a otro nombre sin mover la configuración. Logs en JSON.
- Sesiones: `JWT_EXPIRATION_MINUTES` (15), `REFRESH_EXPIRATION_DAYS` (14), `REFRESH_MAX_LIFETIME_DAYS` (30). Si cambias `JWT_SECRET`, los access tokens vigentes dejan de servir (los usuarios renuevan con su refresh token).
- Las imágenes del sitio se guardan en `sites/{tenantId}/`. Si ya tenías imágenes del catálogo anterior bajo `catalog/`, deja ambos prefijos en la política IAM hasta limpiarlas.
- Pool de conexiones: `DB_POOL_SIZE` (10 por defecto). Si escalas a varios dynos, `dynos × pool` no debe pasar el límite de conexiones de tu plan de Postgres.
- Tras el primer arranque con el admin creado, elimina `ADMIN_PASSWORD` y cambia su contraseña con `PATCH /users/{id}`.
- Front-ends en Heroku: pon sus URLs en `CORS_ALLOWED_ORIGINS` (varias separadas por coma) y envía el token en `Authorization: Bearer`.

---

## 13. Qué falta por verificar y riesgos conocidos

**Verificado (ejecutado o comprobado):**

- Sintaxis de las **84 clases Java** con `javac`; **ninguna llamada entre clases del proyecto** quedó sin resolver (los únicos símbolos faltantes son de librerías que no existen en mi entorno).
- **Migraciones V1 + V2 + V3 en PostgreSQL 16 real**, con datos del esquema anterior y sobre base vacía.
- **Sentencia de guardado con control de versión** (`INSERT … ON CONFLICT … WHERE version = ?`) en PostgreSQL real: primer guardado, guardado con versión correcta, guardado con versión vieja (se rechaza **sin pisar** el contenido), independencia entre clientes, restricción "el JSON debe ser un objeto", y rechazo de `\u0000` por JSONB.
- **Consumo atómico del refresh token** (`UPDATE … WHERE revoked_at IS NULL`): de dos peticiones simultáneas solo una gana.
- **Lógica pura** (21 comprobaciones): sanitizado de texto, SHA-256, tokens de 256 bits, expresiones regulares de URLs, WhatsApp, slugs y nombres de archivo (anti *path traversal*).

**No verificado (hay que correrlo en tu equipo):**

- Compilación con las librerías reales, arranque de Spring Boot y `./mvnw test`. Escribí pruebas para refresh token, sesión, validación del JSON y usuarios, pero **no pude ejecutarlas**.
- Hibernate `ddl-auto: validate` contra el esquema nuevo (sobre todo `refresh_tokens.family_id` ↔ `UUID`).
- Subida real a S3.

**Puntos concretos a vigilar:**

1. **Jackson 3.** `JsonCodec` usa `tools.jackson.databind.json.JsonMapper` (Jackson 3, el predeterminado en Spring Boot 4). Es el **único** archivo que toca Jackson. Si no compila por ese import, tu proyecto está en Jackson 2: cambia los dos imports por `com.fasterxml.jackson.databind.*` y maneja la excepción comprobada. La prueba `JsonCodecTest` te lo confirma de inmediato.
2. **`JdbcTemplate`.** `SiteConfigRepository` lo inyecta; debe venir con `spring-boot-starter-data-jpa`. Si Spring dice que no encuentra el bean, agrega `spring-boot-starter-jdbc` al `pom.xml`.
3. **Consultas `@Modifying` de `JpaRefreshTokenRepository`** (JPQL `update`/`delete`): son simples, pero es lo primero a revisar si falla el arranque.
4. **Tests con Mockito:** simulan `RefreshTokenEntity` con `mock(...)`. Si tu Mockito no puede simular la clase, hay que darle un setter o un constructor de pruebas.
5. **Migración de datos:** la V3 **no borra** `catalog_items` ni `catalog_item_images`. Cuando confirmes que no las necesitas, ejecuta a mano `db/optional/drop_legacy_catalog.sql` (hazlo con respaldo).

Si algo falla al compilar o arrancar, pega el error y lo corregimos; debería requerir ajustes menores.

---

## 14. Opciones de arquitectura y siguientes pasos

### Estilo del sistema

| Opción | Pros | Contras | Veredicto |
|---|---|---|---|
| **Monolito modular** (actual) | Un despliegue, transacciones simples, barato en Heroku, fronteras claras | Se escala todo junto | ✅ Ideal para empezar |
| Microservicios (auth / catálogo) | Escalado y despliegue independientes | Complejidad operativa, red, consistencia distribuida | ❌ Prematuro; los módulos ya permiten extraerlos después |
| Hexagonal completa en todos los módulos | Máximo desacoplamiento | Más código de mapeo | ⚖️ Hazlo en `catalog` si crecen las reglas |

**Cómo proteger las fronteras:** añade un test de arquitectura con **ArchUnit** (p. ej. "`catalog` no depende de `user`") o adopta **Spring Modulith**, que verifica los módulos y documenta dependencias automáticamente.

### Aislamiento entre clientes (multi-tenancy)

| Estrategia | Cómo funciona | Pros | Contras |
|---|---|---|---|
| **Columna `tenant_id`** (actual) | Tablas compartidas; cada fila lleva su cliente y toda consulta filtra por él | Simple, barato, 1 solo esquema y 1 solo despliegue; ideal en Heroku | El aislamiento depende de **no olvidar el filtro** en cada consulta nueva |
| Esquema por cliente | Un esquema de PostgreSQL por cliente | Aislamiento más fuerte, backups por cliente | Migraciones × N clientes, más complejidad operativa |
| Base de datos por cliente | Una BD (y conexión) por cliente | Aislamiento total | Costo y operación altos; difícil en Heroku |

Para pocos y medianos clientes, la columna `tenant_id` es la opción correcta. Para reducir el riesgo de "olvidar el filtro", puedes sumar **defensa en profundidad**:

- **Row Level Security (RLS) de PostgreSQL**: la propia base rechaza filas de otro tenant aunque el código falle (requiere fijar el tenant por conexión; es el refuerzo más sólido).
- **Filtro de Hibernate** (`@Filter`) que aplique `tenant_id` automáticamente a las entidades.
- **Tests de aislamiento** automáticos (ver §12) que corran en cada cambio.

### Subida de imágenes

| Opción | Pros | Contras |
|---|---|---|
| **A. Subida vía API** (actual) | Simple, validación de contenido en el servidor, control total | Consume ancho de banda/RAM del dyno; límite de 30 s en Heroku |
| **B. URL prefirmada de subida (PUT directo a S3)** | El archivo no pasa por tu servidor; soporta archivos grandes | Flujo en 2 pasos (pedir URL → subir → confirmar), validación de contenido más difícil, requiere CORS en el bucket |
| **C. B + procesamiento asíncrono** (Lambda/worker genera miniaturas, re-codifica, escanea malware) | Front más rápido, imágenes optimizadas y más seguras | Más piezas |

Recomendación: quédate en **A** mientras las imágenes sean ≤5 MB; migra a **B/C** si las fotos pesan más o necesitas miniaturas. Delante del bucket, **CloudFront** (`S3_PUBLIC_BASE_URL`) da URLs estables y caché global.

### Autenticación y sesión

| Opción | Estado / cuándo |
|---|---|
| **JWT propio + refresh token con rotación** | ✅ **Implementado** (§5) |
| Refresh token en **cookie HttpOnly** en vez del cuerpo JSON | Recomendado cuando tengas **dominio propio** (`app.norinti.com` + `api.norinti.com`): el JavaScript ya no puede leer el token. Con `*.herokuapp.com` las cookies son *cross-site* y Safari/Firefox las bloquean |
| Cognito / Auth0 / Keycloak | Si necesitas login social, MFA, recuperación de contraseña o SSO entre los front-ends |

### Guardar el JSON: alternativas

| Opción | Pros | Contras |
|---|---|---|
| **Un JSONB por cliente** (actual) | Simple; el front guarda y recupera todo de una vez; sin migraciones para agregar campos; ideal para configuración | Cada guardado reescribe todo (tope 256 KB); no se puede consultar eficientemente "todos los productos de todos los clientes" |
| Tablas relacionales (el catálogo anterior) | Consultas y reportes entre clientes; escrituras parciales | Un endpoint y una migración por cada cambio |
| Híbrido: JSON para `cfg`/`why`/`cats` y tabla para `items` | Lo mejor de ambos si el catálogo crece a miles de productos | Más código |

Si algún cliente llega a cientos de productos con muchas imágenes, el tope de 256 KB y el guardado "todo o nada" son la señal para pasar a la opción híbrida.

### Siguientes pasos recomendados (en orden de valor)

1. **Compilar, correr `./mvnw test` y probar el flujo completo en local** (§9).
2. **Test de integración con Testcontainers** que compruebe: el usuario del cliente A no puede ver ni guardar la configuración del B; guardar con un usuario deshabilitado falla; el refresh reutilizado revoca la familia. Hoy esas garantías están en el código y en pruebas unitarias, pero falta el test de extremo a extremo.
3. **Rate limiting** en `/auth/login`, `/auth/refresh` y `/public/**` (Bucket4j o Resilience4j) + caché/CDN delante de `/public/**`.
4. **Cuota de imágenes por cliente** y limpieza de imágenes huérfanas (las subidas que ya no aparecen en el JSON). Hoy el front las borra con `DELETE /site-config/images/{file}`; una tarea periódica que compare S3 contra el JSON sería más robusta.
5. **Que un ADMIN de Norinti pueda editar la configuración de un cliente** (soporte): p. ej. `PUT /tenants/{id}/site-config`, con auditoría. Hoy solo puede editar la del tenant interno.
6. Cookie `HttpOnly` para el refresh token cuando haya dominio propio.
7. Rol `TENANT_ADMIN` (administra los usuarios de su propio cliente) y recuperación de contraseña.
8. RLS de PostgreSQL como defensa en profundidad (§14, multi-tenancy), monitoreo mínimo (§11) y CI (`./mvnw verify`), y OpenAPI/Swagger (`springdoc-openapi`) para el equipo de front.
