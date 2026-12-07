import type { AuthConfig } from "convex/server";

// Google ID tokens are requested with the Android app's server/web client ID.
export default {
  providers: [{
    type: "customJwt",
    issuer: "https://accounts.google.com",
    applicationID: "860094116041-uofjhmji8vndnhdvv4s29rd2k0pq95sn.apps.googleusercontent.com",
    jwks: "https://www.googleapis.com/oauth2/v3/certs",
    algorithm: "RS256",
  }],
} satisfies AuthConfig;
