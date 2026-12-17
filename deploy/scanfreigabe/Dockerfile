# Minimale Windows-Freigabe (Samba) nur für den Eingangsordner von hausAkte – Ziel für „Scan in Netzwerkordner“.
FROM alpine:3.21
RUN apk add --no-cache samba-server samba-common-tools
COPY start.sh /start.sh
RUN chmod +x /start.sh
EXPOSE 445
ENTRYPOINT ["/start.sh"]
