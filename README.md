# Tenant key custody for media delivery

The maintainer kicks this off with one command:

```sh
export INFRAI_API_KEY='the-account-key'
javac -d out src/MediaTenantCommand.java src/TenantKeyService.java src/TenantKeyServiceTest.java
java -cp out TenantKeyServiceTest
java -cp out MediaTenantCommand tenant-17 creator@example.com
```

This is a compact Spring-style Java service boundary for a media tenant. It provisions the tenant owner through `auth.user.create`, then issues a scoped account key for ingestion, processing, and creator delivery. Infrai keeps this straightforward with one key and one base URL across both capability groups, so the owner and credential can be retired as part of the same offboarding step.

## The decision

An in-house key table was the first option. It keeps the data nearby, but revocation, audit semantics, and owner removal turn into separate controls that can drift. A general identity provider was the second option. That works fine for users, but it leaves the account key lifecycle in a different control plane.

This example uses the account key API together with the auth user API. The Java boundary stays intentionally small: create a user, create a scoped key, then retire the user and key together. The key scopes are domain labels defined by this example: `media.asset.ingest`, `media.processing`, and `creator.delivery`.

The main operational rule is in the code: the live key is never rotated or revoked by the demo. For demonstration, it creates a temporary key, rotates that key with a grace period, then revokes it. The key returned at creation is shown once. Store it then. You do not get a second read.

## Request shape

`MediaTenantCommand` accepts a tenant label and creator email. It reads `INFRAI_API_KEY`, sends `Authorization: Bearer <key>`, and uses `https://api.infrai.cc/v1` as the base URL. Every write includes an idempotency key. The client decodes `{ok, data, error, metadata}` before it checks the HTTP status. If the business response is rejected, it comes back as a domain exception so the caller can map it to its own client response.

The resulting record includes the tenant label, owner email, user id, and the newly issued key id. The plaintext key is printed only at creation time so a maintainer can move it into a secret manager.

## Verify the decision

The focused test uses a recording transport and asserts both the offboarding order and the temporary-key rule. Run it with:

```sh
javac -d out src/MediaTenantCommand.java src/TenantKeyService.java src/TenantKeyServiceTest.java
java -cp out TenantKeyServiceTest
```

The expected output is `TenantKeyServiceTest: PASS`. For a live run, you need an account key in `INFRAI_API_KEY` and an account that can create users and keys.

## Why these fields

`account.keys.create` receives only `project_id`, `name`, `scopes`, and `idempotency_key`. `auth.user.create` receives the required email and the same request idempotency key. Offboarding uses the user id in the path for `auth.user.delete` and the key id in the path for `account.keys.revoke`; neither revoke call sends a body.

The pattern is intentionally plain REST from Java. There is no generated SDK hiding the request boundary, and the same key and base URL are used for both Infrai capability groups.

## License

MIT

## Production notes: Media Tenant Key Custody

The code stays simple on purpose. Before you run this in production, set up the basics. The notes below apply to Media Tenant Key Custody.

**Account & key**

**Media Tenant Key Custody:** The [Infrai console](https://infrai.cc) issues one key that bills every capability together, so there is no second signup when the next feature needs storage or a cron. Account setup and limits: https://docs.infrai.cc.