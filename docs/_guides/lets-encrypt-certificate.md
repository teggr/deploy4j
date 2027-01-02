---
layout: page
title: Let's Encrypt Certificate for SSL
---

This guide demonstrates how to deploy your application with free, automatically-renewed SSL/TLS certificates from Let's Encrypt using Traefik's built-in ACME (Automatic Certificate Management Environment) support.

## When to Use Let's Encrypt

Let's Encrypt certificates are ideal when:

* You have a public domain name pointing to your server
* You want automatic certificate renewal (certificates are valid for 90 days and auto-renew)
* You need trusted SSL certificates recognized by all browsers
* You want zero-cost SSL/TLS encryption for production applications

The HTTP-01 example below requires public inbound access to port 80. For a tailnet-only server, use the [DNS-01 homelab guide](#tailscale-homelab-with-dns-01) instead; DNS-01 does not require public inbound access.

## Prerequisites

For the HTTP-01 example below, ensure you have:

1. **A registered domain name** (e.g., `yourdomain.com` or `app.yourdomain.com`)
2. **DNS configured** with an A record pointing to your server's IP address
3. **Port 80 and/or 443 accessible** from the public internet
4. **Email address** for Let's Encrypt registration and renewal notifications

You can verify your DNS is configured correctly:

```shell
# Check if your domain resolves to your server IP
nslookup yourdomain.com

# Or using dig
dig yourdomain.com +short
```

## Configuration

Traefik provides comprehensive Let's Encrypt support through ACME certificate resolvers. To enable it, modify your `config/deploy.yml` file:

### Basic HTTP Challenge Configuration

The HTTP-01 challenge is the most common method. Let's Encrypt verifies domain ownership by making an HTTP request to your domain:

```yaml
# Service configuration
service: your-service-name
image: your-docker-image

# Server configuration with HTTPS labels
servers:
  web:
    hosts:
      - your-server-ip
    labels:
      traefik.http.routers.yourservice.entrypoints: websecure
      traefik.http.routers.yourservice.rule: Host(`yourdomain.com`)
      traefik.http.routers.yourservice.tls: true
      traefik.http.routers.yourservice.tls.certresolver: letsencrypt

# Traefik configuration for HTTPS with Let's Encrypt
traefik:
  options:
    publish:
      - "443:443"
    volume:
      - "/etc/deploy4j/letsencrypt:/letsencrypt"
  args:
    entryPoints.web.address: ":80"
    entryPoints.websecure.address: ":443"
    entryPoints.web.http.redirections.entryPoint.to: websecure
    entryPoints.web.http.redirections.entryPoint.scheme: https
    certificatesResolvers.letsencrypt.acme.email: "your-email@example.com"
    certificatesResolvers.letsencrypt.acme.storage: "/letsencrypt/acme.json"
    certificatesResolvers.letsencrypt.acme.httpChallenge.entryPoint: web
```

### Configuration Breakdown

#### Service Labels

* `traefik.http.routers.yourservice.entrypoints: websecure` - Use the HTTPS entry point (port 443)
* `traefik.http.routers.yourservice.rule: Host(\`yourdomain.com\`)` - Route traffic for your domain
* `traefik.http.routers.yourservice.tls: true` - Enable TLS for this router
* `traefik.http.routers.yourservice.tls.certresolver: letsencrypt` - Use the Let's Encrypt certificate resolver

#### Traefik Configuration

* `publish: "443:443"` - Expose HTTPS port 443
* `volume: "/etc/deploy4j/letsencrypt:/letsencrypt"` - Persist Let's Encrypt certificates within the deploy4j data directory
* `entryPoints.web.address: ":80"` - Define HTTP entry point (required for HTTP challenge)
* `entryPoints.websecure.address: ":443"` - Define HTTPS entry point
* `entryPoints.web.http.redirections.*` - Automatically redirect HTTP to HTTPS
* `certificatesResolvers.letsencrypt.acme.email` - Your email for Let's Encrypt notifications
* `certificatesResolvers.letsencrypt.acme.storage` - Where to store certificates
* `certificatesResolvers.letsencrypt.acme.httpChallenge.entryPoint: web` - Use HTTP challenge on port 80

## Deployment

After updating your `config/deploy.yml` and preparing the server, deploy your application:

```shell
# For initial setup
deploy4j setup --version <your-version>

# For updates to existing deployment
deploy4j traefik reboot
deploy4j deploy --version <your-version>
```

The first deployment will:
1. Start Traefik with Let's Encrypt configuration
2. Request a certificate from Let's Encrypt for your domain
3. Install the certificate and begin serving HTTPS traffic
4. Set up automatic renewal (certificates renew automatically before expiration)

## Accessing Your Application

Once deployed, your application will be accessible via HTTPS with a valid, trusted certificate:

```
https://yourdomain.com
```

Browsers will show a secure padlock icon, and the certificate will be trusted without warnings.

## Certificate Renewal

Let's Encrypt certificates are valid for 90 days. Traefik automatically handles renewal:

* Traefik checks for certificate expiration
* Certificates are automatically renewed ~30 days before expiration
* No manual intervention required
* Renewal notifications are sent to the email you configured

## Staging Environment (Testing)

When first setting up Let's Encrypt, it's recommended to test with the staging environment to avoid hitting rate limits:

```yaml
traefik:
  options:
    publish:
      - "443:443"
    volume:
      - "/etc/deploy4j/letsencrypt:/letsencrypt"
  args:
    entryPoints.web.address: ":80"
    entryPoints.websecure.address: ":443"
    entryPoints.web.http.redirections.entryPoint.to: websecure
    entryPoints.web.http.redirections.entryPoint.scheme: https
    certificatesResolvers.letsencrypt.acme.email: "your-email@example.com"
    certificatesResolvers.letsencrypt.acme.storage: "/letsencrypt/acme.json"
    certificatesResolvers.letsencrypt.acme.httpChallenge.entryPoint: web
    certificatesResolvers.letsencrypt.acme.caServer: "https://acme-staging-v02.api.letsencrypt.org/directory"
```

The staging certificates won't be trusted by browsers, but you can verify the process works. Use a separate storage file such as `/letsencrypt/acme-staging.json` for staging. Once confirmed, remove the `caServer` line, switch back to `/letsencrypt/acme.json`, and recreate Traefik to use production certificates.

## Multiple Domains

To support multiple domains or subdomains, configure multiple routers:

```yaml
servers:
  web:
    hosts:
      - your-server-ip
    labels:
      # Main domain
      traefik.http.routers.yourservice.entrypoints: websecure
      traefik.http.routers.yourservice.rule: Host(`yourdomain.com`)
      traefik.http.routers.yourservice.tls: true
      traefik.http.routers.yourservice.tls.certresolver: letsencrypt
      # Additional domain
      traefik.http.routers.yourservice-www.entrypoints: websecure
      traefik.http.routers.yourservice-www.rule: Host(`www.yourdomain.com`)
      traefik.http.routers.yourservice-www.tls: true
      traefik.http.routers.yourservice-www.tls.certresolver: letsencrypt
```

Traefik will automatically request and manage separate certificates for each domain.

## Complete Example

Here's a complete example with a Spring Boot application using Let's Encrypt:

```yaml
service: my-spring-app
image: myregistry/my-spring-app

servers:
  web:
    hosts:
      - 203.0.113.10
    labels:
      traefik.http.routers.my-spring-app.entrypoints: websecure
      traefik.http.routers.my-spring-app.rule: Host(`app.example.com`)
      traefik.http.routers.my-spring-app.tls: true
      traefik.http.routers.my-spring-app.tls.certresolver: letsencrypt

registry:
  username:
    - DOCKER_USERNAME
  password:
    - DOCKER_PASSWORD

env:
  clear:
    SPRING_DATASOURCE_URL: jdbc:postgresql://203.0.113.10:5432/mydb
    SPRING_DATASOURCE_USERNAME: dbuser
    SPRING_DATASOURCE_PASSWORD: dbpass

ssh:
  key_path:
    - PRIVATE_KEY
  key_passphrase:
    - PRIVATE_KEY_PASSPHRASE
  known_hosts_path:
    - KNOWN_HOSTS_PATH

traefik:
  options:
    publish:
      - "443:443"
    volume:
      - "/etc/deploy4j/letsencrypt:/letsencrypt"
  args:
    entryPoints.web.address: ":80"
    entryPoints.websecure.address: ":443"
    entryPoints.web.http.redirections.entryPoint.to: websecure
    entryPoints.web.http.redirections.entryPoint.scheme: https
    certificatesResolvers.letsencrypt.acme.email: "admin@example.com"
    certificatesResolvers.letsencrypt.acme.storage: "/letsencrypt/acme.json"
    certificatesResolvers.letsencrypt.acme.httpChallenge.entryPoint: web
```

## Troubleshooting

### Certificate Not Being Issued

1. **Check DNS configuration**: Ensure your domain resolves to your server's IP
   ```shell
   nslookup yourdomain.com
   ```

2. **Verify port 80 is accessible**: Let's Encrypt needs to reach your server on port 80
   ```shell
   curl -I http://yourdomain.com
   ```

3. **Check Traefik logs**: Look for ACME errors
   ```shell
   deploy4j traefik logs
   ```

4. **Verify acme.json permissions**: Must be 600
   ```shell
   ssh root@your-server-ip "ls -la /letsencrypt/acme.json"
   ```

### Rate Limits

See the current [Let's Encrypt rate limits](https://letsencrypt.org/docs/rate-limits/). Use staging while testing and honor the logged retry-after time if you hit a limit.

### Certificate Expired

If your certificate expires (rare with auto-renewal):

1. Check Traefik logs for renewal errors
2. Ensure your server was online during renewal attempts
3. Manually trigger renewal by restarting Traefik:
   ```shell
   deploy4j traefik reboot
   ```

### HTTP Redirect Not Working

If HTTP doesn't redirect to HTTPS, verify:
1. Port 80 is published and accessible
2. The redirection configuration is in the Traefik args
3. Both `web` and `websecure` entry points are configured

## Tailscale homelab with DNS-01

This walkthrough targets **deploy4j 0.0.6 and Traefik v3.6.2**, the versions used for [storybook.rebelcraft.dev](https://github.com/teggr/storybook-uploader/pull/7). It uses Porkbun for authoritative DNS, `storybook.example.dev` as the application hostname and `100.81.113.45` as the server's Tailscale IPv4 address. Replace these examples with your own values. Other versions may differ; verify their defaults and options before upgrading.

### DNS and network prerequisites

1. Join the deployment machine, server and clients to the tailnet. Confirm that SSH to the server's Tailscale address works and that the [tailnet access policy](https://tailscale.com/kb/1337/policy-syntax) permits clients to reach the intended ports.
2. Find the **authoritative DNS host** for your domain (`dig NS example.dev +short`). This may not be the registrar: buying a domain from Porkbun does not necessarily mean Porkbun hosts its DNS. At the authoritative provider, add an **A** record with host/name `storybook` and value `100.81.113.45` to make `storybook.example.dev`. For `example.dev` itself, use the provider's apex notation, commonly `@`, with the same address.
3. Remove conflicting A and AAAA records. Add AAAA only if the intended Tailscale IPv6 path is configured and reachable. If the DNS provider offers HTTP proxying, use **DNS-only**, not proxied, records for direct tailnet access.

The public A record discloses the tailnet address but does not make the application publicly reachable: clients still need Tailscale connectivity and permission. Do not substitute a public IP or enable public forwarding to obtain a certificate. Public DNS, Tailscale MagicDNS and split DNS are different resolution paths; check which resolver each client actually uses. Some local resolvers apply DNS-rebinding protection to private-address answers. If public DNS returns the expected A record but a client resolver does not, inspect its logs and test with another resolver; if necessary, configure a narrow exception for this hostname rather than disabling protection globally.

With DNS-01, Traefik creates a public TXT record at `_acme-challenge.storybook.example.dev` through the DNS provider's API. Let's Encrypt validates that TXT record, not public reachability of the A-record target. No public inbound port 80 or 443 is needed; Traefik still needs outbound DNS (including UDP/TCP 53), provider API and ACME HTTPS connectivity. DNS-01 provides neither application authentication nor tailnet-only ingress. Set Tailscale access controls and an appropriate host firewall/bind-address policy separately. Docker-published ports can bypass ordinary host firewall rules, depending on the Docker/firewall setup; verify the effective rules and test from both allowed and denied networks.

### Install and configure

Install the pinned CLI with JBang, and initialize deploy4j in your application directory:

```shell
jbang app install --name deploy4j --force --fresh dev.deploy4j:deploy4j-cli:0.0.6
deploy4j init
```

Publish a versioned application image to your registry first. The example below assumes `mydockeruser/myapp` listens on container port 8080, exposes a `GET /up` endpoint returning 200 and includes `curl`. Substitute your actual image, tag, port and health endpoint. Ensure the application accepts `storybook.example.dev` in its Host allowlist; for storybook-uploader this is `STORYBOOK_ALLOWED_HOSTS=storybook.example.dev`.

Replace the generated `config/deploy.yml` with the following, adjusting the hostname, IP, email, image and SSH user:

```yaml
service: storybook-uploader
image: mydockeruser/myapp
minimum_version: 0.0.6

servers:
  web:
    hosts:
      - 100.81.113.45
    labels:
      traefik.http.routers.storybook-uploader-web.rule: "Host(`storybook.example.dev`)"
      traefik.http.routers.storybook-uploader-web.entrypoints: "websecure"
      traefik.http.routers.storybook-uploader-web.tls: "true"
      traefik.http.routers.storybook-uploader-web.tls.certresolver: "letsencrypt"
      traefik.http.services.storybook-uploader-web.loadbalancer.server.port: "8080"
    healthcheck:
      port: 8080
      path: /up

registry:
  username:
    - DOCKER_USERNAME
  password:
    - DOCKER_PASSWORD

ssh:
  user: root
  port: 22
  key_path:
    - PRIVATE_KEY
  known_hosts_path:
    - KNOWN_HOSTS_PATH
  strict_host_key_checking: true

traefik:
  image: traefik:v3.6.2
  options:
    publish: "443:443"
    volume: "/etc/deploy4j/letsencrypt:/letsencrypt"
  args:
    entryPoints.web.address: ":80"
    entryPoints.websecure.address: ":443"
    entryPoints.web.http.redirections.entryPoint.to: "websecure"
    entryPoints.web.http.redirections.entryPoint.scheme: "https"
    entryPoints.web.http.redirections.entryPoint.permanent: true
    certificatesResolvers.letsencrypt.acme.email: "admin@example.dev"
    certificatesResolvers.letsencrypt.acme.storage: "/letsencrypt/acme.json"
    certificatesResolvers.letsencrypt.acme.dnschallenge: true
    certificatesResolvers.letsencrypt.acme.dnschallenge.provider: "porkbun"
  env:
    secret:
      - PORKBUN_API_KEY
      - PORKBUN_SECRET_API_KEY
```

For an apex domain, replace the Host rule with ``Host(`example.dev`)`` and use that hostname in the verification commands. In deploy4j 0.0.6, `traefik.publish` defaults to true and publishes **80:80**; `traefik.options.publish` adds **443:443**, not a replacement for port 80. Both mappings above bind on all host interfaces by default. Port 80 is optional for DNS-01, but is used here for the HTTP redirect. To bind only to a specific host address, disable the default with `traefik.publish: false` and provide explicit Docker `publish` mappings for the intended address and ports; verify the bindings and firewall behavior on your host.

The resolver, ACME and DNS-01 settings are **static** Traefik arguments, not labels. When converting an HTTP-01 setup, remove its `httpChallenge` setting. The router settings are **dynamic** Docker labels: all four router labels must name the same router as the Host rule (`storybook-uploader-web` here), and `tls.certresolver` must match `letsencrypt`. The explicit service port directs Traefik to the application's internal port. The healthcheck is separate: deploy4j 0.0.6 enables it when a port or path is specified; use a working endpoint and an image with `curl`.

Create Porkbun API credentials and [enable API access for the specific domain](https://kb.porkbun.com/article/190-getting-started-with-the-porkbun-api). Use the narrowest domain and DNS permissions the provider offers. For other authoritative providers, choose the appropriate provider and credential names from the [Traefik DNS provider list](https://doc.traefik.io/traefik/v3.6/reference/install-configuration/tls/certificate-resolvers/acme/#providers).

On the deploying machine, ensure `.deploy4j/secrets` is gitignored (add it to your application's `.gitignore` if necessary), restrict its permissions and edit it privately:

```shell
mkdir -p .deploy4j
touch .deploy4j/secrets
chmod 600 .deploy4j/secrets
git check-ignore .deploy4j/secrets
```

Add these entries with your real values, without committing or sharing the file:

```properties
DOCKER_USERNAME=<registry username>
DOCKER_PASSWORD=<registry access token>
PRIVATE_KEY=<absolute path to your SSH private key>
KNOWN_HOSTS_PATH=<absolute path to your verified SSH known_hosts file>
PORKBUN_API_KEY=<Porkbun API key>
PORKBUN_SECRET_API_KEY=<Porkbun secret API key>
```

Verify the server's SSH host key through a trusted channel before adding it to `known_hosts`. If the private key is encrypted, add `key_passphrase: [PRIVATE_KEY_PASSPHRASE]` under `ssh` and supply that secret too. The exact DNS credential name is `PORKBUN_SECRET_API_KEY`, **not** `PORKBUN_API_SECRET`. Put credentials in `traefik.env.secret`, not the application's top-level `env`, labels or committed YAML. deploy4j uploads proxy secrets to the host for Traefik; a compromised host or Docker administrator can read them and use the DNS API, so protect the host and rotate exposed keys.

Prepare persistent ACME storage on the server before the first deployment, using the same SSH user configured above. This example runs the default Traefik container as root:

```shell
ssh root@100.81.113.45 'install -d -m 700 /etc/deploy4j/letsencrypt; if [ ! -e /etc/deploy4j/letsencrypt/acme.json ]; then install -m 600 /dev/null /etc/deploy4j/letsencrypt/acme.json; fi; chmod 600 /etc/deploy4j/letsencrypt/acme.json'
deploy4j setup --version <published-image-tag>
deploy4j traefik logs -n 200
```

`setup` bootstraps Docker where permitted and deploys the tagged image. Ports 80 and 443 must be available on the host. Retain the mounted directory across container recreation for renewals; `acme.json` contains private keys and must remain mode 600 and accessible to Traefik. Back it up securely and **do not delete it** to troubleshoot.

For later changes, static proxy arguments or new/changed proxy environment variables require **recreation**, not `traefik restart`:

```shell
deploy4j traefik reboot
deploy4j deploy --version <published-image-tag>
```

The reboot uploads proxy secrets and recreates Traefik; deploy separately to apply application labels or environment changes. Traefik is shared on a host: recreation briefly interrupts other applications, and a different repository can undo these settings on its next reboot. Coordinate the change and keep the shared proxy configuration, credentials and storage consistent across services.

### Diagnose DNS-01 propagation and interception

Inspect the **completed attempt** in `deploy4j traefik logs -n 200`. A short propagation delay is normal; a timeout is a failed attempt, and waiting 24 hours does not resume it. Cached negative answers may need to expire before a new attempt succeeds. Query the TXT record **while an attempt is active**, since the client normally removes it afterwards. Substitute the actual zone and authoritative nameserver:

```shell
# On the homelab host: system resolver and configured recursive resolvers
cat /etc/resolv.conf
dig _acme-challenge.storybook.example.dev TXT
dig @1.1.1.1 _acme-challenge.storybook.example.dev TXT
dig @8.8.8.8 _acme-challenge.storybook.example.dev TXT
dig NS example.dev +short
dig @<authoritative-nameserver> _acme-challenge.storybook.example.dev TXT +norecurse

# From Traefik's network namespace (requires an available netshoot image)
docker cp traefik:/etc/resolv.conf /tmp/traefik-resolv.conf
cat /tmp/traefik-resolv.conf
docker run --rm --network container:traefik nicolaka/netshoot dig @<authoritative-nameserver> _acme-challenge.storybook.example.dev TXT +norecurse
docker run --rm --network container:traefik nicolaka/netshoot dig @1.1.1.1 _acme-challenge.storybook.example.dev TXT

# Independent DNS-over-HTTPS lookup, ideally also from another network
curl -fsS 'https://cloudflare-dns.com/dns-query?name=_acme-challenge.storybook.example.dev&type=TXT' -H 'accept: application/dns-json'
```

Inspect status, answer and flags, not just `+short`: a direct authoritative response normally has `aa`; a recursive response may have `ra` and lack `aa`. Also check delegations/CNAMEs and each authoritative server. In the working homelab, issuance timed out after about ten minutes with `NS fortaleza.ns.porkbun.com.:53 returned NXDOMAIN for _acme-challenge.storybook.rebelcraft.dev`, although public DNS-over-HTTPS showed the TXT record. Direct authoritative queries received recursive, non-authoritative replies; even `dig @203.0.113.1 ...` returned an answer, evidence of interception (that address is documentation-only, not a DNS service). The responsible network component was not identified. Changing the configured resolver alone does not necessarily bypass transparent port-53 interception.

Keep normal authoritative checks when they work. **Only after diagnosing unreachable or intercepted authoritative queries**, the following conditional addition under `traefik.args` worked in that environment:

```yaml
    certificatesResolvers.letsencrypt.acme.dnschallenge.resolvers: "1.1.1.1:53,8.8.8.8:53"
    certificatesResolvers.letsencrypt.acme.dnschallenge.propagation.disableANSChecks: true
    certificatesResolvers.letsencrypt.acme.dnschallenge.propagation.requireAllRNS: true
```

Recreate Traefik with `deploy4j traefik reboot`. This skips authoritative **prechecks** only; TXT checks through **all** configured recursive resolvers and Let's Encrypt's independent validation remain in place. It does not repair DNS interception or guarantee the recursive queries bypass it. Do not disable all propagation checks. In the homelab, issuance completed about two minutes after recreation, HTTPS returned 200 with a trusted Let's Encrypt certificate, and ACME state persisted on the host.

### Troubleshooting and verification

* **`TRAEFIK DEFAULT CERT`, hostname mismatch or `ERR_CERT_AUTHORITY_INVALID`:** inspect the presented certificate and ACME logs, not just the browser cache. A default certificate often means issuance failed or the intended router was not selected. `.dev` is HSTS-preloaded: browsers cannot proceed through a certificate warning; disabling HSTS or certificate validation is not a fix.
* **Wrong router name:** inspect the running app container's labels. In the original installation, copied TLS labels targeted a different router, causing Traefik to try to certify a container name rather than the desired hostname. Match every router label to the Host rule and the resolver name to the static configuration.
* **HTTP-01 failure:** Let's Encrypt cannot reach public HTTP on a tailnet-only address. Remove HTTP-01 and use DNS-01 rather than exposing the host.
* **Credentials or `API_ACCESS_DISABLED`:** confirm both exact Porkbun variable names exist in the proxy's secret configuration and deploying machine's secrets, not just the application environment. Enable API access for the domain in Porkbun, check the DNS host and recreate Traefik. Avoid printing secret values in logs or support requests.
* **Rate limits:** check the [failed-authorization limits](https://letsencrypt.org/docs/rate-limits/) and honor any logged retry-after time. Avoid repeated production attempts while debugging. To test, set `certificatesResolvers.letsencrypt.acme.caServer: "https://acme-staging-v02.api.letsencrypt.org/directory"` and use separate storage `/letsencrypt/acme-staging.json` (create it with mode 600 as above), then reboot. Staging certificates are intentionally untrusted. After validation, remove `caServer`, restore `/letsencrypt/acme.json`, and reboot for production.

From an authorized tailnet client, verify without `-k` or browser exceptions:

```shell
dig storybook.example.dev A +short
curl -v https://storybook.example.dev/
openssl s_client -connect storybook.example.dev:443 -servername storybook.example.dev -verify_hostname storybook.example.dev -verify_return_error </dev/null | openssl x509 -noout -subject -issuer -dates -ext subjectAltName
deploy4j traefik logs -n 200
ssh root@100.81.113.45 'ls -l /etc/deploy4j/letsencrypt/acme.json'
```

Confirm successful certificate issuance in the logs, the expected hostname, trusted issuer and expiry, a successful normal HTTPS response from the application (200 for the worked installation), and persisted mode-600 ACME storage. For renewal, keep Traefik running, the storage mounted and writable, DNS API credentials valid, public DNS delegation correct, and outbound DNS/API/ACME connectivity available.

## References

* Inspired by: [Secure your Kamal app deployments with Let's Encrypt](https://dennmart.com/articles/secure-your-kamal-app-deployments-with-lets-encrypt/) by Dennis Martinez
* [Traefik ACME Documentation](https://doc.traefik.io/traefik/reference/install-configuration/tls/certificate-resolvers/acme/)
* [Let's Encrypt Documentation](https://letsencrypt.org/docs/)
* [Let's Encrypt Rate Limits](https://letsencrypt.org/docs/rate-limits/)
