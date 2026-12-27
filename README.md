# KISS DNS

Privacy-focused DNS diagnostics and Android DNS protection project.

## Project direction

KISS DNS is being developed as a hybrid platform:

- **Web PWA:** installable dashboard, settings, resolver diagnostics, and documentation.
- **Native Android app:** the component that will provide device-wide DNS protection through Android's `VpnService`.
- **DNS core:** resolver, filtering, caching, and protocol handling.

## Important security and platform boundary

A Progressive Web App cannot create an Android VPN tunnel, change the phone's system DNS, or intercept DNS requests from other apps. The web application is a dashboard and diagnostic tool. Device-wide protection requires the separately installed native Android application and explicit Android VPN permission.

The initial web release does not claim to protect all device traffic. Its resolver test sends a test DNS query to Cloudflare's public DNS-over-HTTPS endpoint.

## Development status

- [x] Public GitHub repository initialized
- [ ] Installable PWA shell and dashboard
- [ ] Resolver connectivity diagnostics
- [ ] Native Android VPN service
- [ ] DNS forwarding, filtering, and caching
- [ ] IPv4, IPv6, UDP, and TCP test coverage
- [ ] Security review and real-device testing

## Run locally

Serve the repository root over HTTPS or localhost. For example:

```bash
python -m http.server 8000
```

Then open `http://localhost:8000`.

## Privacy

The web MVP does not require an account and does not intentionally store browsing history. A resolver test sends the queried test domain to the selected DNS provider. Browser and hosting providers may still process ordinary connection metadata.

## License

No license has been selected yet. Until a license is added, all rights are reserved by the repository owner; public visibility does not automatically grant permission to reuse the code.
