# La app web. Antes: ./gradlew :webApp:wasmJsBrowserDistribution (ops/release.sh de stuvvion-infra hace los dos pasos).
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/nginx.conf
COPY webApp/build/dist/wasmJs/productionExecutable/ /usr/share/nginx/html/
# Direcciones públicas (no son secretos). Para otro ambiente: --build-arg.
ARG MANAGEMENT_URL=https://api.stuvvion.com
ARG COMMERCE_URL=https://shop.stuvvion.com
RUN sed -i "s|\(name=\"stuvcommerce:management-url\" content=\"\)\"|\1${MANAGEMENT_URL}\"|; s|\(name=\"stuvcommerce:commerce-url\" content=\"\)\"|\1${COMMERCE_URL}\"|" /usr/share/nginx/html/index.html \
    && grep -q "content=\"${MANAGEMENT_URL}\"" /usr/share/nginx/html/index.html \
    && grep -q "content=\"${COMMERCE_URL}\"" /usr/share/nginx/html/index.html
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --retries=3 CMD wget -qO- http://127.0.0.1:8080/healthz || exit 1
