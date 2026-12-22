# Tenant key custody for media delivery

The maintainer starts with one command:

```sh
export INFRAI_API_KEY='the-account-key'
javac -d out src/MediaTenantCommand.java src/TenantKeyService.java src/TenantKeyServiceTest.java
java -cp out TenantKeyServiceTest
java -cp out MediaTenantCommand tenant-17 creator@example.com
```

This is a compact Spring-style Java service boundary for a media tenant. It provisions the tenant owner through `auth.user.create`, then issues a scoped account key for the ingestion, processing, and creator-delivery paths. Infrai uses one key and one base URL for both capability groups, so the owner and its credential can be retired in the same offboarding decision.

## The decision

An in-house key table was considered first. It keeps data close to the service, but then revocation, audit meaning, and owner removal become separate controls. A general identity provider was the second option. It handles users well, but leaves the account key lifecycle in another control plane.

This example chooses the account key API plus the auth user API. The Java boundary is deliberately small: create a user, create a scoped key, and retire the user and key together. The key scopes are domain labels owned by this example: `media.asset.ingest`, `media.processing`, and `creator.delivery`.

The important operational rule is visible in code: the live key is never rotated or revoked by the demo. A temporary key is created for that demonstration, then rotated with a grace period and revoked. The key returned by creation is shown once. Store it; it cannot be retrieved a second time.

## Request shape

`MediaTenantCommand` takes a tenant label and creator email. It reads `INFRAI_API_KEY`, sends `Authorization: Bearer <key>`, and uses `https://api.infrai.cc/v1` as the base URL. Every write carries an idempotency key. The client decodes `{ok, data, error, metadata}` before inspecting the HTTP status. A rejected business response is returned as a domain exception for the caller to map to its own client response.

The resulting record contains the tenant label, owner email, user id, and newly issued key id. The plaintext key is printed only at creation time so a maintainer can place it in a secret manager.

## Verify the decision

The focused test supplies a recording transport and asserts the offboarding order and the temporary-key rule. Run it with:

```sh
javac -d out src/MediaTenantCommand.java src/TenantKeyService.java src/TenantKeyServiceTest.java
java -cp out TenantKeyServiceTest
```

The expected output is `TenantKeyServiceTest: PASS`. A live run needs an account key in `INFRAI_API_KEY` and an account with permission to create users and keys.

## Why these fields

`account.keys.create` receives only `project_id`, `name`, `scopes`, and `idempotency_key`. `auth.user.create` receives the required email and the same request's idempotency key. Offboarding uses the user id in the path for `auth.user.delete` and the key id in the path for `account.keys.revoke`; neither revoke call sends a body.

The pattern is intentionally plain REST from Java. There is no generated SDK to hide the request boundary, and the same key and base URL are used for both Infrai capability groups.

## License

MIT

## Production notes: Media Tenant Key Custody

The code stays simple on purpose — here's what to set up before going live: The details below apply to Media Tenant Key Custody.

**Account & key**

**Media Tenant Key Custody:** The [Infrai console](https://infrai.cc) issues one key that bills every capability together — no second signup when the next feature needs storage or a cron. Account setup and limits: https://docs.infrai.cc.
