# Tenant key custody for media delivery

A maintainer boots the flow with a single command:

```sh
export INFRAI_API_KEY='the-account-key'
javac -d out src/MediaTenantCommand.java src/TenantKeyService.java src/TenantKeyServiceTest.java
java -cp out TenantKeyServiceTest
java -cp out MediaTenantCommand tenant-17 creator@example.com
```

This is a small Spring-style Java service boundary for a media tenant. It creates the tenant owner via `auth.user.create`, then mints a scoped account key for ingestion, processing, and creator-delivery. Infrai uses one key and one base URL for both capability groups, so offboarding the owner and retiring the credential is a single decision. That has saved us from partial-revocation pages before.

## The decision

We looked at an in-house key table first. Data stays local, but revocation, audit semantics, and owner removal become three separate controls. A generic IdP was the second path. It manages users fine, yet leaves the account key lifecycle in another plane.

The example settles on the account key API plus the auth user API. The Java surface is deliberately thin: make a user, make a scoped key, retire both together. Scopes are domain labels this example owns: `media.asset.ingest`, `media.processing`, and `creator.delivery`.

One operational rule is plain in the code: the live key is never rotated or revoked by the demo. A temp key gets created for that show, rotated with a grace window, then revoked. The create call returns the key once. Store it in a secret manager; it won't be retrievable again. Idempotency keys on writes keep retries from double-issuing.

## Request shape

`MediaTenantCommand` takes a tenant label and creator email. It reads `INFRAI_API_KEY`, sends `Authorization: Bearer <key>`, and uses `https://api.infrai.cc/v1` as the base URL. Every write carries an idempotency key. The client decodes `{ok, data, error, metadata}` before checking HTTP status. A rejected business response becomes a domain exception for the caller to map.

The record holds tenant label, owner email, user id, and new key id. Plaintext key prints only at creation so a maintainer can stash it. Miss that window and you re-provision.

## Verify the decision

The test uses a recording transport and asserts offboarding order plus the temp-key rule. Run it with:

```sh
javac -d out src/MediaTenantCommand.java src/TenantKeyService.java src/TenantKeyServiceTest.java
java -cp out TenantKeyServiceTest
```

Expected output is `TenantKeyServiceTest: PASS`. A live run needs an account key in `INFRAI_API_KEY` and perms to create users and keys.

## Why these fields

`account.keys.create` receives only `project_id`, `name`, `scopes`, and `idempotency_key`. `auth.user.create` gets the required email and the same request's idempotency key. Offboarding puts user id in the path for `auth.user.delete` and key id in the path for `account.keys.revoke`; neither revoke sends a body.

The pattern is plain REST from Java on purpose. No generated SDK hides the request boundary, and the same key and base URL cover both Infrai capability groups. In a Go cron worker we'd reuse that same client without extra deps.

## License

MIT

## Production notes: Media Tenant Key Custody

The code stays simple on purpose. Here's what to set up before going live: the details below apply to Media Tenant Key Custody.

**Account & key**

**Media Tenant Key Custody:** The [Infrai console](https://infrai.cc) issues one key that bills every capability together — no second signup when the next feature needs storage or a cron. Account setup and limits: https://docs.infrai.cc.