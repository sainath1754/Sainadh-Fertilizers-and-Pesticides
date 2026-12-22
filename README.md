# 🌿 Sainadh Fertilizers & Pesticides

### *Enterprise Agriculture E-Commerce Platform & AI-Powered Plant Disease Diagnostic System*

---

## 📌 Table of Contents
1. [Overview & Problem Statement](#-overview--problem-statement)
2. [What This Platform Solves](#-what-this-platform-solves)
3. [How It Works (End-to-End Workflow)](#-how-it-works-end-to-end-workflow)
4. [Why This Architecture?](#-why-this-architecture)
5. [System Architecture Diagram](#-system-architecture-diagram)
6. [Data Flow: AI Plant Disease Advisor](#-data-flow-ai-plant-disease-advisor)
7. [Core Features & Modules](#-core-features--modules)
8. [Technology Stack](#-technology-stack)
9. [Database Schema](#-database-schema)
10. [Project Directory Structure](#-project-directory-structure)
11. [Setup & Installation](#-setup--installation)
12. [API Reference](#-api-reference)
13. [Configuration Reference](#-configuration-reference)
14. [Troubleshooting & FAQ](#-troubleshooting--faq)
15. [Dedication](#-dedication)

---

## 🌾 Overview & Problem Statement

Agriculture is the backbone of global food security, yet farmers worldwide lose **20% to 40% of their crop yields annually** to preventable plant pathogens, fungal infections, and pest infestations. 

### The Problem:
* **Delayed Diagnosis:** Traditional crop disease diagnosis relies on visiting agronomists or sending samples to distant agricultural labs, taking days or weeks. By the time advice arrives, crop damage is often irreversible.
* **Misdiagnosis & Ineffective Chemicals:** Farmers frequently misidentify foliar symptoms (e.g., confusing *Early Blight* with *Septoria Leaf Spot*), applying inappropriate or banned chemical combinations that waste money, harm soil biology, and breed pathogen resistance.
* **Fragmented Supply Chain:** Even after knowing the disease, farmers struggle to procure genuine, unadulterated fertilizers and pesticides tailored to specific crop ailments.

---

## 💡 What This Platform Solves

**Sainadh Fertilizers & Pesticides** bridges the gap between **instant artificial intelligence diagnosis** and **reliable agricultural commerce**:

1. **Instant Foliar Diagnosis:** Farmers upload a leaf photo from any phone or computer. A custom **Vision Transformer (ViT-B/16)** classifies the condition across **38 PlantVillage disease classes** spanning 14 major agricultural crops (Tomato, Potato, Apple, Corn, Grape, Pepper, Cherry, etc.) in milliseconds.
2. **Hallucination-Free Treatment Advice (RAG):** Rather than relying on generic generative AI, the system integrates a **Retrieval-Augmented Generation (RAG)** pipeline powered by **Sentence-BERT** and a **FAISS vector database**. It retrieves verified treatment protocols and chemical spray dosages directly from **ICAR** (Indian Council of Agricultural Research) and **FAO** (Food and Agriculture Organization) standards.
3. **Integrated Agri-Commerce:** Farmers can immediately browse, evaluate, and purchase recommended fertilizers, fungicides, and bactericides through an enterprise-grade, secure e-commerce storefront backed by **Redis caching**, **dual authentication**, and **ACID transactions**.

---

## ⚙️ How It Works (End-to-End Workflow)

```
[Farmer / Browser]
       │
       ▼ (1. Upload leaf image via Drag & Drop)
[JavaScript / FileReader]
       │
       ▼ (2. Encode to Base64 data URL)
[POST /disease-advisor/api/diagnose]
       │
       ▼ (3. CSRF Verification & Spring Security Auth Check)
[PlantDiseaseAdvisorController]
       │
       ▼ (4. Delegate request to PythonAIService)
[PythonAIService (RestTemplate / WebClient)]
       │
       ▼ (5. HTTP POST http://localhost:5000/api/end-to-end)
[Python Flask AI Microservice (Port 5000)]
       │
       ├─► (6. Decode Base64 to RGB PIL Image)
       ├─► (7. Preprocess: Resize 224x224, Patchify 16x16, Normalize)
       ├─► (8. ViT-B/16 Inference: Multi-Head Self-Attention over 196 patches)
       │       Result: "Tomato Early Blight" (94.7% confidence)
       ├─► (9. RAG Query: "Tomato Early blight treatment pesticide management")
       ├─► (10. SBERT Encoding → FAISS Vector Similarity Search)
       └─► (11. Synthesize treatment prescription from ICAR/FAO knowledge base)
       │
       ▼ (12. Return structured JSON)
[Spring Boot Backend (Port 8080)]
       │
       ▼ (13. Map to DiseaseAdvisoryResponse DTO)
[Browser UI (disease-advisor.html)]
       │
       ▼ (14. Render animated confidence bar, disease tags, prescription, and sources)
```

---

## 🏛️ Why This Architecture?

The system is deliberately structured as a **Decoupled Polyglot Hybrid Micro-Architecture**:

### 1. Why Decouple Spring Boot (Java) and Flask (Python)?
* **Spring Boot (Java 21/25):** The enterprise standard for business logic, order management, financial calculations, multi-layered security filters, session handling, and robust database transactions (JPA/Hibernate with MySQL).
* **Python Microservice:** The dominant ecosystem for machine learning and scientific computing (PyTorch, Torchvision, FAISS, Sentence-Transformers).
* **Isolation of Concerns:** Heavy ML inference workloads run in an isolated Python process that can scale independently, utilize GPU acceleration, or be hosted in a separate container without risking the stability of customer transactions or cart operations.

### 2. Why Vision Transformer (ViT-B/16) over Classical CNNs?
* Traditional CNNs (ResNet, VGG) rely on localized receptive fields through convolutional kernels.
* Plant diseases often present with **global spatial patterns**: concentric bullseye rings (*Early Blight*), marginal chlorosis, or systemic leaf-vein discoloration.
* ViT-B/16 splits the leaf into **16×16 non-overlapping patches** and uses **12 layers of multi-head self-attention** to model global dependencies across the entire leaf simultaneously, resulting in superior feature representation and robustness against lighting and rotation variations.

### 3. Why RAG (Retrieval-Augmented Generation) with FAISS?
* **Zero Hallucination:** In agriculture, prescribing the wrong chemical concentration (e.g., copper hydroxide vs. sulfur) can burn an entire crop. Generative LLMs are prone to hallucinating dosages.
* **Deterministic Grounding:** RAG searches a curated knowledge base of scientific agronomic documents indexed via **FAISS L2 distance** and **Sentence-BERT (`all-MiniLM-L6-v2`)**.
* **Dynamic Knowledge Updates:** New diseases, biological controls, or updated government-approved pesticides can be added to the vector index instantly without retraining the heavy vision model.

### 4. Why Redis with Graceful Fallback?
* High-traffic e-commerce operations (product browsing, category filtering, cart counters) are cached in **Redis** with a 5-minute TTL.
* If Redis is stopped or fails in production, the custom `RedisFallbackConfig` catches connection exceptions and immediately falls back to direct MySQL queries with **zero service downtime**.

### 5. Why Dual Authentication (Session + JWT)?
* **Thymeleaf Web Portal:** Leverages Spring Security session-based authentication with automatic CSRF tokens to safeguard against Cross-Site Request Forgery.
* **REST API Endpoints:** Simultaneously supports stateless **JWT (JSON Web Tokens)** signed with HMAC-SHA256, allowing mobile apps or external agricultural IoT devices to authenticate seamlessly.

---

## 📐 System Architecture Diagram

```
┌────────────────────────────────────────────────────────────────────────┐
│                         FRONTEND (Thymeleaf + JS)                      │
│                                                                        │
│   ├── Home Dashboard (/home)        ├── Product Store (/store)         │
│   ├── Shopping Cart (/cart)         ├── Orders Management (/orders)    │
│   ├── About & History (/about)      └── 💬 Chatbot & Advisor (/chatbot)│
└───────────────────────────────────┬────────────────────────────────────┘
                                    │ HTTP / HTTPS (Port 8080)
┌───────────────────────────────────▼────────────────────────────────────┐
│                    SPRING BOOT BACKEND (Java 21/25)                    │
│                                                                        │
│   ├── Security Filter Chain:                                           │
│   │   ├── JwtAuthFilter (REST API)                                     │
│   │   ├── UsernamePasswordAuthenticationFilter                         │
│   │   └── CSRF Protection (Web forms & AJAX)                           │
│   │                                                                    │
│   ├── Controllers:                                                     │
│   │   ├── AuthController & ApiAuthController                           │
│   │   ├── StoreController & CartController                             │
│   │   ├── OrderController (User history & Admin status updates)        │
│   │   └── ChatbotController (Conversational AI + Foliar Leaf Diagnosis)│
│   │                                                                    │
│   ├── Services & Repositories:                                         │
│   │   ├── UserService, ProductService, CartService, OrderService       │
│   │   ├── EmailService (HTML Invoicing & Customer Receipts)            │
│   │   ├── CustomUserDetailsService (Brute-Force Lockout Defense)       │
│   │   └── PythonAIService (HTTP Client with 60s Timeout)               │
│   │                                                                    │
│   ├── Caching: Redis (TTL: 5 min) with RedisFallbackConfig             │
│   └── Persistence: Spring Data JPA / Hibernate 6.4                     │
└──────────────┬──────────────────────────────────────────┬──────────────┘
               │                                          │
               ▼ REST API Call                            ▼ JDBC / Cache
┌──────────────────────────────────────┐   ┌─────────────────────────────┐
│      PYTHON AI SERVICE (Port 5000)   │   │  PERSISTENCE & CACHE        │
│                                      │   │                             │
│  ├── Flask REST API (CORS Enabled)   │   │  ├── MySQL Database 8.x     │
│  ├── Endpoints:                      │   │  │   (Users, Products,      │
│  │   ├── /health                     │   │  │    Cart, Orders)         │
│  │   ├── /api/predict                │   │  │                          │
│  │   ├── /api/advise                 │   │  └── Redis Server (Port 6379│
│  │   └── /api/end-to-end             │   │      (Catalog & Cart Cache) │
│  │                                   │   └─────────────────────────────┘
│  ├── ViT-B/16 Vision Transformer     │
│  │   (12 Layers, 12 Heads, 38 Classes│
│  │                                   │
│  ├── RAG Pipeline                    │
│  │   ├── Sentence-BERT Embeddings    │
│  │   ├── FAISS Vector Store          │
│  │   └── ICAR/FAO Knowledge Base     │
└──────────────────────────────────────┘
```

---

## 📊 Data Flow: AI Plant Disease Advisor

```
Browser (JS)             Spring Boot (8080)          Python Flask (5000)
    │                            │                            │
    │ 1. Upload & Base64 Encode  │                            │
    ├───────────────────────────►│                            │
    │ POST /disease-advisor/...  │                            │
    │                            │ 2. Validate & Extract User │
    │                            │    Session / Credentials   │
    │                            │                            │
    │                            │ 3. Forward JSON Payload    │
    │                            ├───────────────────────────►│
    │                            │ POST /api/end-to-end       │
    │                            │                            │ 4. Decode Base64 to Image
    │                            │                            │ 5. ViT-B/16 Inference
    │                            │                            │ 6. SBERT FAISS Query
    │                            │                            │ 7. Build Treatment Advice
    │                            │ 8. Return Diagnosis JSON   │
    │                            │◄───────────────────────────┤
    │ 9. Return JSON to Client   │                            │
    │◄───────────────────────────┤                            │
    │                            │                            │
    ▼                            ▼                            ▼
[Render Result: Disease, Confidence %, ICAR/FAO Prescriptions, Top 5 Preds]
```

---

## ✨ Core Features & Modules

### 1. 💬 Unified Chatbot & 🌿 Plant Disease Advisor (`/chatbot`)
* **Merged Agricultural Intelligence Hub:** Combines 24/7 conversational farm care with instant computer vision foliar diagnosis — both styled in the application's clean, light-green organic theme.
* **38 Disease Categories across 14 Crops:** Accurately diagnoses Bacterial Spot, Early Blight, Late Blight, Scab, Black Rot, Common Rust, Powdery Mildew, Mosaic Virus, Leaf Curl, and Healthy states.
* **Scientific Agronomic Prescriptions:** Detailed breakdown of causal organism, visible symptoms, chemical controls (fungicides/bactericides with precise g/L dilution ratios), biological controls (*Trichoderma*, *Bacillus subtilis*), and cultural crop management practices.
* **Seamless Conversational Follow-up:** Diagnosed diseases can be immediately discussed with the farm assistant in the chat panel to ask about dilution schedules, prices, or store recommendations.

### 2. 🛒 Agricultural E-Commerce & Checkout with Delivery Address
* **Product Catalog:** High-nitrogen, phosphorus, and potassium fertilizers, organic bio-fertilizers, selective herbicides, and broad-spectrum pesticides.
* **Shopping Cart & Address Form:** Real-time item count badge, quantity adjustment, and shipping checkout form capturing recipient name, phone, delivery address, city, state, PIN code, and payment method (Cash on Delivery, UPI, Net Banking).
* **Automated Itemized Email Receipts:** `EmailService` automatically dispatches a complete HTML order confirmation invoice directly to the customer's email address upon checkout.

### 3. 📦 Role-Based Order Management (`/orders`)
* **Administrator Privileges (`admin` / `sainadh1754@gmail.com`):**
  * Access to **all customer orders** placed across the entire platform.
  * Real-time dashboard metrics: Total Orders Placed, Gross Revenue, Pending/Processing Orders, and Delivered Orders.
  * Inline status modification dropdown to transition orders between `PLACED`, `PROCESSING`, `SHIPPED`, `DELIVERED`, and `CANCELLED`.
* **Customer Privileges:**
  * Customers see **only their own** order history, delivery details, itemized breakdown, and live tracking status badge.

### 4. 🛡️ Enterprise Security & Resilience
* **BCrypt Password Hashing:** 12-round salted hashing.
* **Brute-Force Account Lockout:** Automatically locks user accounts after 5 consecutive failed login attempts to prevent dictionary attacks.
* **Dual Authentication:** Secure cookie-based web session management alongside stateless JWT authentication.
* **Graceful Degradation:** If the Python ML microservice or Redis goes offline, user-friendly error banners and automatic database fallbacks prevent site crashes.

---

## 💻 Technology Stack

| Domain | Technology | Purpose |
|---|---|---|
| **Backend Framework** | Spring Boot 3.2.5 | Enterprise Web MVC, REST APIs, Dependency Injection |
| **Language** | Java 21 / 25 | High-performance compiled runtime |
| **Security** | Spring Security 6, JWT (`jjwt 0.12.5`), BCrypt | Multi-layered authentication, authorization, CSRF |
| **View Engine** | Thymeleaf 3, Thymeleaf Security 6 | Server-rendered responsive HTML views |
| **Persistence** | Spring Data JPA, Hibernate 6.4 | Object-Relational Mapping (ORM) & database repository abstraction |
| **Database** | MySQL 8.x | Relational database for persistent storage |
| **Caching Layer** | Redis, Spring Cache Abstraction | Low-latency in-memory cache with fallback mechanism |
| **ML Runtime** | Python 3.10+ & Flask 3.0 | Dedicated microservice for AI model inference |
| **Vision Model** | Vision Transformer (`ViT-B/16`) | 12-layer multi-head self-attention leaf disease classifier |
| **Embeddings & Search** | Sentence-BERT (`all-MiniLM-L6-v2`), FAISS | Vector indexing and semantic retrieval of agronomic advice |
| **LLM Generation** | Google Gemini API (`google-genai`, configurable via `.env`) | Grounded treatment synthesis from retrieved docs with template fallback |
| **Build & Utilities** | Maven Wrapper (`mvnw`), Lombok 1.18.46 | Dependency management and boilerplate elimination |

---

## 🗄️ Database Schema

```
┌─────────────────────────────────┐          ┌─────────────────────────────────┐
│              users              │          │            products             │
├─────────────────────────────────┤          ├─────────────────────────────────┤
│ id              BIGINT [PK]     │          │ id              BIGINT [PK]     │
│ username        VARCHAR(50) [U] │          │ name            VARCHAR(255)    │
│ email           VARCHAR(255)[U] │          │ description     VARCHAR(500)    │
│ password        VARCHAR(255)    │          │ price           DOUBLE          │
│ full_name       VARCHAR(255)    │          │ category        VARCHAR(50)     │
│ role            VARCHAR(20)     │          │ image_url       VARCHAR(255)    │
│ locked          BOOLEAN         │          │ stock           INT             │
│ failed_attempts INT             │          └────────────────┬────────────────┘
└────────────────┬────────────────┘                           │
                 │                                            │
                 │ 1:N                                        │ 1:N
                 ▼                                            ▼
┌─────────────────────────────────┐          ┌─────────────────────────────────┐
│           cart_items            │          │           order_items           │
├─────────────────────────────────┤          ├─────────────────────────────────┤
│ id              BIGINT [PK]     │          │ id              BIGINT [PK]     │
│ user_id         BIGINT [FK]     │          │ order_id        BIGINT [FK] ────┐
│ product_id      BIGINT [FK] ────┼──────────┼─► product_id    BIGINT [FK]     │
│ quantity        INT             │          │ quantity        INT             │
└─────────────────────────────────┘          │ price           DOUBLE          │
                                             └─────────────────────────────────┘
                                                              │ N:1
                                             ┌────────────────▼────────────────┐
                                             │             orders              │
                                             ├─────────────────────────────────┤
                                             │ id              BIGINT [PK]     │
                                             │ user_id         BIGINT [FK]     │
                                             │ total_amount    DOUBLE          │
                                             │ status          VARCHAR(20)     │
                                             │ ordered_at      DATETIME        │
                                             └─────────────────────────────────┘
```

---

## 📁 Project Directory Structure

```
fertilizers/
├── pom.xml                                  # Maven dependencies & build configuration
├── project-run.txt                          # Plain-text step-by-step execution guide
├── commands.txt                             # Database queries & reference commands
├── mvnw / mvnw.cmd                          # Cross-platform Maven wrappers
│
├── python_ai_service/                       # 🐍 Python ML Microservice (Port 5000)
│   ├── app.py                               # Flask REST API (/api/end-to-end, /health)
│   ├── config.py                            # ViT dimensions, paths, 38 class names
│   ├── .env.example                         # Example Gemini API key and model config
│   ├── requirements.txt                     # PyTorch, Torchvision, FAISS, Sentence-BERT, google-genai
│   ├── checkpoints/                         # Trained model weights (best_model.pth)
│   ├── models/
│   │   ├── __init__.py
│   │   ├── vit_model.py                     # ViT-B/16 architecture (patch embed + 12 blocks)
│   │   └── rag_module.py                    # SBERT + FAISS vector search & recommendation
│   ├── utils/
│   │   ├── __init__.py
│   │   └── preprocessing.py                 # 224x224 resize & ImageNet tensor normalization
│   └── knowledge_base/
│       ├── agronomic_knowledge.py           # Generator for knowledge vector index
│       └── docs/
│           └── agronomic_knowledge.json     # Curated ICAR/FAO disease treatment documents
│
└── src/main/
    ├── java/com/sainadh/fertilizers/
    │   ├── FertilizersApplication.java      # Application entrypoint
    │   ├── config/
    │   │   ├── SecurityConfig.java          # Spring Security filter chain, BCrypt, session
    │   │   ├── WebConfig.java               # RestTemplate bean configuration (60s timeout)
    │   │   ├── JwtUtil.java                 # HMAC-SHA256 JWT generator & validator
    │   │   ├── JwtAuthFilter.java           # Stateless JWT request filter
    │   │   ├── RedisConfig.java             # Redis cache manager
    │   │   └── RedisFallbackConfig.java     # Zero-downtime cache fallback
    │   ├── controller/
    │   │   ├── OrderController.java         # 📦 User order history & Admin order status updates
    │   │   ├── ChatbotController.java       # 💬 Unified agricultural chatbot & leaf diagnosis API
    │   │   ├── StoreController.java         # Product browsing & filtering
    │   │   ├── CartController.java          # Shopping cart actions & address checkout
    │   │   ├── AuthController.java          # Web login & registration
    │   │   ├── ApiAuthController.java       # REST JWT login & registration
    │   │   ├── HomeController.java          # Dashboard view
    │   │   ├── AboutController.java         # Brand story
    │   │   └── PlantDiseaseAdvisorController.java # Legacy redirect (/disease-advisor -> /chatbot)
    │   ├── model/
    │   │   ├── DiseaseAdvisoryResponse.java # DTO for Python ML response
    │   │   ├── User.java                    # JPA Entity: users
    │   │   ├── Product.java                 # JPA Entity: products
    │   │   ├── CartItem.java                # JPA Entity: cart_items
    │   │   ├── OrderRecord.java             # JPA Entity: orders
    │   │   └── OrderItem.java               # JPA Entity: order_items
    │   ├── repository/                      # Spring Data JPA repositories
    │   ├── service/
    │   │   ├── EmailService.java            # HTML receipt generator and email dispatcher
    │   │   ├── PythonAIService.java         # HTTP client invoking Python AI service
    │   │   ├── ProductService.java          # Product catalog with Redis caching
    │   │   ├── CartService.java             # Cart management
    │   │   ├── OrderService.java            # Transactional order placement with delivery info
    │   │   └── CustomUserDetailsService.java# Authentication & lockout handling
    │   └── init/
    │       └── DataInitializer.java         # Seeds initial products and admin account
    │
    └── resources/
        ├── application.properties           # Datasource, Redis, JWT & Python service configs
        ├── static/css/                      # Stylesheets
        └── templates/                       # Thymeleaf HTML views
            ├── fragments/layout.html        # Unified navbar & 2026 footer
            ├── chatbot.html                 # 💬 Unified Chatbot & Leaf Disease Scanner
            ├── cart.html                    # 🛒 Shopping cart with shipping checkout form
            ├── orders.html                  # 📦 User order history and Admin control panel
            ├── store.html                   # Store catalog
            ├── home.html                    # Home dashboard
            ├── login.html                   # Login page
            ├── register.html                # Registration page
            └── about.html                   # About page
```

---

## 🚀 Setup & Installation

### Prerequisites
* **Java 21 or Java 25 JDK** installed with `JAVA_HOME` configured
* **Python 3.10+** with `pip`
* **MySQL 8.x** server
* **Redis Server** (Optional: application will automatically fall back to MySQL if unavailable)
* **Maven 3.8+** (Optional: Maven wrapper `mvnw` is included in the project)

---

### Step 1: Clone & Configure MySQL
1. Log into your local MySQL instance:
   ```sql
   CREATE DATABASE IF NOT EXISTS sainadh_fertilizers;
   ```
2. Open `src/main/resources/application.properties` and configure your local database credentials:
   ```properties
   spring.datasource.url=jdbc:mysql://localhost:3306/sainadh_fertilizers?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
   spring.datasource.username=<your_mysql_username>
   spring.datasource.password=<your_mysql_password>
   ```
   *(Note: Tables and sample products are auto-created on first application startup).*

---

### Step 2: Set Up & Run the Python AI Service (Port 5000)
1. Open a terminal and navigate to the Python service directory:
   ```bash
   cd python_ai_service
   ```
2. Create and activate a Python virtual environment:
   ```bash
   # Windows
   python -m venv venv
   .\venv\Scripts\activate

   # Linux / macOS
   python3 -m venv venv
   source venv/bin/activate
   ```
3. Install dependencies:
   ```bash
   pip install -r requirements.txt
   ```
4. *(Optional)* Configure Gemini API for RAG generation by copying `.env.example` to `.env` in `python_ai_service/`:
   ```bash
   cp .env.example .env
   ```
   Set `GEMINI_API_KEY` and `GEMINI_MODEL` (defaults to `gemini-2.5-flash`). If `GEMINI_API_KEY` is omitted or the API call fails, `rag_module.py` automatically falls back to the built-in template output.
5. *(Optional)* Place your trained model checkpoint (`best_model.pth`) inside `python_ai_service/checkpoints/`.
6. Launch the Flask AI microservice:
   ```bash
   python app.py
   ```
   *The service will start on `http://localhost:5000` with endpoints `/health` and `/api/end-to-end`.*

---

### Step 3: Run the Spring Boot Application (Port 8080)
1. Open a second terminal in the project root (`fertilizers/`):
   ```bash
   # Windows
   .\mvnw.cmd clean compile
   .\mvnw.cmd spring-boot:run

   # Linux / macOS
   ./mvnw clean compile
   ./mvnw spring-boot:run
   ```
2. Once started, open your browser and navigate to:
   ```
   http://localhost:8080
   ```
3. Sign in using the default administrative account initialized on startup:
   * **Username:** `admin`
   * **Password:** *(Configured during initialization in `DataInitializer.java` / `application.properties`)*

---

## 📡 API Reference

### 1. Plant Disease Advisor API (Spring Boot Proxy)
| Method | Endpoint | Description | Headers / Auth |
|---|---|---|---|
| `GET` | `/disease-advisor` | Renders the Disease Advisor UI | Session Cookie |
| `POST` | `/disease-advisor/api/diagnose` | Accepts `{ "image_base64": "..." }`, proxies to Python, and returns structured diagnosis | Session or JWT + CSRF |

### 2. Python AI Service Endpoints (Internal / Direct)
| Method | Endpoint | Request Body | Response |
|---|---|---|---|
| `GET` | `/health` | *None* | Health status, device (CPU/CUDA), model loaded flags |
| `POST` | `/api/predict` | `{ "image_base64": "..." }` | Top 5 predicted classes & confidence scores |
| `POST` | `/api/advise` | `{ "disease_label": "..." }` | RAG treatment prescription for a disease label |
| `POST` | `/api/end-to-end` | `{ "image_base64": "...", "user_id": 123 }` | Full diagnosis: disease, crop, confidence, treatment, citations |

### 3. Authentication & Store REST APIs
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/auth/register` | Register a new user account via JSON |
| `POST` | `/api/auth/login` | Authenticate and obtain a stateless Bearer JWT |
| `GET` | `/store` | Browse catalog products |
| `POST` | `/cart/checkout` | Process order checkout |

---

## ⚙️ Configuration Reference

Key application properties (`src/main/resources/application.properties`):

| Property | Default Value | Description |
|---|---|---|
| `server.port` | `8080` | Web server listening port |
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/sainadh_fertilizers...` | MySQL connection string |
| `spring.jpa.hibernate.ddl-auto` | `update` | Automatically creates and updates schema |
| `spring.data.redis.host` | `localhost` | Redis server hostname |
| `spring.data.redis.port` | `6379` | Redis server port |
| `spring.cache.redis.time-to-live`| `300000` | Redis cache TTL in milliseconds (5 minutes) |
| `app.jwt.expiration-ms` | `86400000` | JWT token validity window (24 hours) |
| `python.ai.service.url` | `http://localhost:5000` | URL of the Python AI microservice |
| `python.ai.service.timeout-seconds` | `60` | HTTP read timeout for AI inference calls |

---

## ❓ Troubleshooting & FAQ

#### 1. "Failed to connect to Python AI Service" or "Service Offline"
* **Cause:** The Flask server on port 5000 is not running or crashed.
* **Resolution:** Open a terminal, navigate to `python_ai_service/`, and run `python app.py`. Verify `http://localhost:5000/health` returns `{"status":"ok"}`.

#### 2. "Access denied for user 'root'@'localhost'"
* **Cause:** Incorrect MySQL credentials in `application.properties`.
* **Resolution:** Update `spring.datasource.username` and `spring.datasource.password` to match your local MySQL installation.

#### 3. "Redis connection refused"
* **Cause:** Redis server is not running on port 6379.
* **Resolution:** This is non-fatal! `RedisFallbackConfig` handles this gracefully and queries MySQL directly. To enable Redis caching, start your Redis server (`redis-server`).

#### 4. "Lombok / Annotation Processing Errors during build"
* **Cause:** Java compiler mismatch with older Lombok versions.
* **Resolution:** Run `./mvnw clean compile -U`. The project uses Lombok `1.18.46` which supports Java 21+.

---

## ❤️ Dedication

Every line of code in this project carries the weight of gratitude that words can never fully express.

**Dedicated with love and respect to Suresh Swamy Naidu Pragada 💓**
