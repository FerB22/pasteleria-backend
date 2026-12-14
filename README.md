# API Backend — Pastelería Mil Sabores

Backend monolítico modular desarrollado con **Spring Boot 3.3.4**, **Java 21** y **Spring Security + JWT**, encargado de la gestión integral de usuarios, catálogo de productos, pedidos y boletas de Pastelería Mil Sabores.

---

## 1. Arquitectura y Tecnologías

- **Lenguaje:** Java 21 (LTS)
- **Framework:** Spring Boot 3.3.4 (`web`, `data-jpa`, `validation`, `security`)
- **Autenticación y Autorización:** JSON Web Tokens (JWT) con control de acceso basado en roles (`ADMIN`, `VENDEDOR`, `CLIENTE`)
- **Base de datos:**
  - **Producción / Desarrollo principal:** PostgreSQL
  - **Pruebas / Entorno local:** H2 Database en memoria (consola H2 restringida por seguridad)
- **Documentación interactiva:** SpringDoc OpenAPI / Swagger UI
- **Puerto de red:** `8080`

### Módulos del sistema (4 módulos)
1. **Usuarios y Autenticación (`/api/v1/usuarios`):** Registro con validación Módulo 11 de RUT, inicio de sesión con emisión de JWT, renovación de token (`/refresh`) y cálculo de beneficios comerciales.
2. **Catálogo de Productos (`/api/v1/productos`):** Gestión de tortas, postres y especialidades con control de stock y categorías.
3. **Pedidos y Checkout (`/api/v1/pedidos`):** Proceso de compra transaccional (`@Transactional`), cálculo centralizado de descuentos y despacho en servidor, y seguimiento de estados.
4. **Detalle de Pedidos / Boletas (`/api/v1/detalles`):** Líneas de productos, cantidades, dedicatorias y subtotales asociados a cada pedido.

---

## 2. Requisitos y Pasos de Ejecución

### Requisitos previos
- **JDK 21** instalado y configurado (`JAVA_HOME`).
- **Maven 3.9+** (o usar el wrapper `./mvnw` incluido en el proyecto).
- **PostgreSQL 15+** (opcional si se ejecuta con perfil de pruebas H2).

### Variables de entorno
Antes de iniciar el servidor, configure las siguientes variables de entorno (o defínalas en su IDE):

```bash
export JWT_SECRET="clave_secreta_segura_minimo_32_caracteres"
export DB_URL="jdbc:postgresql://localhost:5432/pasteleria_db"
export DB_USERNAME="postgres"
export DB_PASSWORD="tu_password"
