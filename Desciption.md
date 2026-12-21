# simpleChat – System Architecture

## 1. Overview

**SimpleChat** is a web-based application deployed on **CSC Rahti**, which is a container platform based on **Red Hat OpenShift**.

The application consists of four main workloads:

- `o4-web` – Web application, presenting the simpleChat interface to users.
- `o4-server` – Backend Java server, based on existing code from [O4-server](https://github.com/anttijuu/O4-server).
- `o4-ai-bot` – AI bot that communicates with the backend and an external Groq API.
- `o4-welcome-bot` – Welcome bot component.

The application components run as workloads inside an OpenShift project. Internal communication between services uses the OpenShift cluster network.

The name **SimpleChat** is the user-facing application name. The internal deployment and service names retain their existing `o4-` prefixes.

## 2. Deployment Environment

The application is hosted on:

- **Cloud platform:** CSC Rahti
- **Container orchestration:** Red Hat OpenShift
- **Deployment boundary:** OpenShift Project
- **Management interface:** OpenShift CLI (`oc`)

The application workloads are deployed as OpenShift Deployments.

### Application Deployments

| Deployment | Purpose |
|---|---|
| `o4-web` | simpleChat web application |
| `o4-server` | Backend Java server |
| `o4-ai-bot` | AI bot, that permanently stays on AIBot channel |
| `o4-welcome-bot` | Welcome bot, which welcomes every user when they join main channel |

Each of the four deployments has one running replica.

## 3. Backend Server and Existing Code

The backend server is based on existing code from the following repository:

**GitHub:** https://github.com/anttijuu/O4-server

The existing O4-server code is used as the foundation for the backend component deployed in Rahti.

The backend is deployed as `o4-server` and is accessible internally through an OpenShift ClusterIP Service.

```text
Service: o4-server
Host: o4-server
Port: 10000
Protocol: TCP
```

## 4. OpenShift Services

The following internal OpenShift Services have been identified:

| Service | Type | Internal port |
|---|---|---|
| `o4-web` | ClusterIP | 8080 |
| `o4-server` | ClusterIP | 10000 |

Both services use the `ClusterIP` type, meaning they are accessible inside the OpenShift cluster and are not directly exposed through a public IP address.

The internal backend service can be reached using:

```text
o4-server:10000
```

## 5. System Components and Communication

### 5.1 Web Application (`o4-web`)

The `o4-web` component contains `server.js`, which acts as the web application's server-side entry point.

It provides the simpleChat interface that users access through their web browsers.

Its responsibilities include:

- Serving the simpleChat web application.
- Handling HTTP requests from the user's browser.
- Communicating with the backend server.
- Connecting the web interface to backend functionality.

The browser communicates with the web application using HTTPS in production, assuming the OpenShift Route is configured with TLS.

The web application's internal OpenShift Service listens on port `8080`.

### 5.2 Backend Server (`o4-server`)

The `o4-server` component provides backend functionality to SimpleChat.

It is based on the existing O4-server code:

https://github.com/anttijuu/O4-server

The `o4-web` component's `server.js` communicates with the backend using TCP.

### 5.3 AI Bot (`o4-ai-bot`)

The AI bot communicates with the backend server using the following configuration:

```text
O4_HOST=o4-server
O4_PORT=10000
```

It also accesses the external Groq API.

The Groq API key is configured as an environment variable inside the o4-ai-bot container. Its value is securely injected from an OpenShift Secret named groq-api, using the key GROQ_API_KEY.

Environment variable: GROQ_API_KEY
Source: OpenShift Secret (groq-api)
Secret key: GROQ_API_KEY

This keeps the API key out of the application's deployment configuration as a hardcoded value.

### 5.4 Welcome Bot (`o4-welcome-bot`)

The welcome bot is deployed as a separate application workload in the OpenShift project.

It connects to the backend server using the same configuration as `o4-ai-bot`:

```text
O4_HOST=o4-server
O4_PORT=10000
```

The welcome bot communicates with `o4-server` through the internal OpenShift network using TCP on port `10000`.


## 6. Communication Architecture

![simpleChat architecture](arch.png)

## 7. Developer Access and Port Forwarding

The application can be managed from a local PC using the OpenShift CLI (`oc`).

As the developer with the necessary Rahti project permissions, I can inspect deployments, services, pods, logs and configuration.

I can also access the backend server locally using OpenShift port forwarding:

```bash
oc port-forward service/o4-server 10000:10000
```

This creates a temporary TCP tunnel between my local PC and the backend server:

```text
My PC: localhost:10000
        |
        | oc port-forward
        |
Rahti: o4-server:10000
```

After establishing the tunnel, I can connect a local application or TCP client to:

```text
localhost:10000
```

**Access limitation:** This port-forwarding access is available to me because I have the required OpenShift permissions and CLI access. Other users cannot use this access method unless they have been granted the necessary permissions and authenticated access to the Rahti project.

Port forwarding is intended for development, debugging and testing. It does not expose the backend service publicly.

## 8. Configuration and Secrets

Application configuration is managed through OpenShift environment variables and Secrets.

For example, the AI bot uses:

```text
O4_HOST=o4-server
O4_PORT=10000
GROQ_API_KEY=<injected from OpenShift Secret>
```

Secrets should not be committed to source control or included in documentation.

To inspect deployment environment variable configuration:

```bash
oc set env deployment/o4-ai-bot --list
```

To list available Secrets:

```bash
oc get secrets
```

## 9. Architecture Summary

SimpleChat follows a multi-component architecture:

1. Users access simpleChat through a web browser.
2. The browser communicates with `o4-web` using HTTPS in production.
3. The `server.js` component inside `o4-web` communicates with `o4-server` using TCP on port 10000.
4. The AI bot communicates with `o4-server` using TCP on port 10000.
5. The AI bot also communicates with the external Groq API over HTTPS.
6. The backend is based on existing code from the O4-server GitHub repository.
7. All application workloads are deployed inside the CSC Rahti OpenShift environment.
8. Developers manage and debug the deployment through the OpenShift CLI and can establish temporary port-forwarding tunnels.

## 10. Route Configuration

The simpleChat web application (`o4-web`) is publicly accessible through an OpenShift Route.

The Route forwards incoming browser requests to the `o4-web` Service on port `8080`.

**Route configuration:**

```text
Route name:       o4-web
Hostname:         o4-web-sdx-assignment-juhanaku.2.rahtiapp.fi
Target service:   o4-web
Target port:      8080
TLS termination:  edge
Wildcard policy:  None
```

The Route uses edge TLS termination. This means HTTPS connections from users are terminated at the OpenShift Router, and requests are forwarded internally to the `o4-web` Service using HTTP.

The application can be accessed at:

https://o4-web-sdx-assignment-juhanaku.2.rahtiapp.fi


---

**Application name:** SimpleChat  
**Backend code:** [O4-server GitHub repository](https://github.com/anttijuu/O4-server)  
**Platform:** CSC Rahti / Red Hat OpenShift  
**Architecture:** Multi-component containerized application  
**Internal service discovery:** OpenShift ClusterIP Services  
**Backend communication:** TCP  
**Web access:** HTTPS in production