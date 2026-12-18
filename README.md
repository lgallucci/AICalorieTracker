# AI Calorie Tracker

Personal Android app that takes a meal photo and sends it to a private backend for
Claude-based calorie estimation.

The Claude key stays on the backend. It must never be added to the Android app,
`local.properties`, or committed to source control.

## Stack

- Android: Kotlin and Jetpack Compose
- Photo capture: Android's built-in camera intent and FileProvider
- Networking: Retrofit and OkHttp
- Backend: TypeScript, Express, and the Anthropic SDK

## First-time setup

Install Android Studio (including a recent JDK, Android SDK 35, and emulator) and
Node.js 22.

1. Start the backend:

   ```bash
   cd backend
   npm install
   cp .env.example .env
   ```

   Put your Anthropic API key in `backend/.env`, then run:

   ```bash
   npm run dev
   ```

2. Open this directory in Android Studio, allow Gradle to sync, and run the `app`
   configuration on an Android emulator.

The default Android development URL is `http://10.0.2.2:8787/`, which maps an
emulator to the host computer. For a physical phone, both devices must reach
each other and you must set `backendBaseUrl` in root `local.properties`, for
example:

```properties
backendBaseUrl=http://192.168.1.20:8787/
```

If `BACKEND_API_KEY` is set in the backend `.env`, add the matching value to
`local.properties`:

```properties
backendApiKey=replace_with_a_long_random_value
```

HTTP cleartext is allowed only by the debug manifest. A remotely distributed
release build should use an HTTPS endpoint.

## Deploy the backend to Google Cloud Run

Cloud Run builds from source; Docker is not required locally. Before deploying,
install and sign in to the [Google Cloud CLI](https://cloud.google.com/sdk/docs/install),
enable billing, and enable the Cloud Run, Cloud Build, Artifact Registry, and
Secret Manager APIs. Your account needs the appropriate
[source deployment and IAM permissions](https://cloud.google.com/run/docs/deploying-source-code#required-roles)
and permission to make the Cloud Run service publicly invokable.

1. In Secret Manager, create two secrets in your project:
   - `anthropic-api-key`: your Anthropic API key.
   - `calorie-tracker-backend-key`: a long, random bearer token for the app.

   Enter the values through the Google Cloud console, without trailing newlines.
   Do not put them in the script or shell command history.
2. Create or choose a dedicated Cloud Run service account. Grant it
   **Secret Manager Secret Accessor** on each of the two secrets. The deploying
   account also needs permission to use this service account. Your Cloud Build
   service account needs the permissions described in the linked deployment
   guide.
3. From the project root, run:

   ```bash
   export GCP_PROJECT_ID="your-project-id"
   export GCP_REGION="us-central1"
   export GCP_SERVICE_ACCOUNT="your-service-account@your-project-id.iam.gserviceaccount.com"
   bash backend/deploy-cloud-run.sh
   ```

   The script deploys the `ai-calorie-tracker` service, pins both secrets to
   version `1`, and sets a maximum of one instance. Override the service name
   with `CLOUD_RUN_SERVICE` and secret versions with `ANTHROPIC_SECRET_VERSION`
   and `BACKEND_SECRET_VERSION`; redeploy after rotating a secret. The script
   replaces the service's existing secret references and sets its scaling,
   memory, concurrency, timeout, service account, and public-invocation policy.
4. Copy the HTTPS service URL printed by the deployment into root
   `local.properties`, with a trailing slash. Add the same backend token stored
   in Secret Manager, then rebuild the app:

   ```properties
   backendBaseUrl=https://your-service-url/
   backendApiKey=your-backend-token
   ```

Cloud Run allows public invocation so the Android app can reach it without
Google sign-in; `/analyze` requires the shared bearer token and `/health` is
public. The token is embedded in the APK and can be extracted, so this is not
strong client authentication. Use HTTPS, keep the APK private, and rotate the
token if exposed. Your project may restrict public Cloud Run services; check
your organization policies if deployment fails. Cloud Run, builds, storage,
Secret Manager, and Claude requests can incur charges; set billing alerts.

## Important

Calorie estimates from an image are approximate. Hidden ingredients, cooking
methods, food density, and serving size can materially change the result.

