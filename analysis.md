# Project Analysis

## Flowchart

```mermaid
graph TD
    A[Start Main.main] --> B{Initialize PythonScriptScheduler};
    B --> C{Get AppConfig instance};
    C --> D{Build StarterParams};
    D --> E{Create ServerStarter};
    E --> F{Initialize Logging};
    F --> G{Initialize Database};
    G --> H{Initialize Netty};
    H --> I{Register API Implementations};
    I --> J{Start Netty Server};
    J --> K{Wait for requests};
    K --> L{Receive Request};
    L --> M{AuthHandler};
    M --> N{ApiHandler};
    N --> O{Router};
    O --> P{CoreServerHandler};
    P --> Q{Send Response};
    Q --> K;
```

## Sequence Diagram

```mermaid
sequenceDiagram
    participant Client
    participant Server
    participant AuthHandler
    participant ApiHandler
    participant Router
    participant CoreServerHandler
    participant ApiImpl

    Client->>Server: HTTP Request
    Server->>AuthHandler: Handle Request
    AuthHandler->>ApiHandler: Forward if authenticated
    ApiHandler->>Router: Route Request
    Router->>ApiImpl: Execute API method
    ApiImpl-->>Router: Return Result
    Router-->>ApiHandler: Return Result
    ApiHandler-->>CoreServerHandler: Forward to CoreServerHandler
    CoreServerHandler->>Server: Handle File Operations
    Server-->>Client: HTTP Response
