-- Une base par microservice (exécuté uniquement à la première création du volume PostgreSQL).
-- Les tables sont créées par Hibernate (ddl-auto=update) au démarrage de chaque service.
CREATE DATABASE freelances_identity;
CREATE DATABASE freelances_core;
CREATE DATABASE freelances_analyse;
