import type { AuthConfig } from "convex/server";

// Firebase ID tokens use the Firebase project ID as audience.
export default {
  providers: [{
    type: "customJwt",
    issuer: "https://securetoken.google.com/rosit-shared-memories",
    applicationID: "rosit-shared-memories",
    jwks: "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com",
    algorithm: "RS256",
  }],
} satisfies AuthConfig;
