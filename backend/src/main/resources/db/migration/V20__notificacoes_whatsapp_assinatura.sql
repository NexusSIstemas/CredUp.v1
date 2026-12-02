CREATE TABLE notificacoes_whatsapp_assinatura (
    id UUID PRIMARY KEY,
    assinatura_id UUID NOT NULL REFERENCES assinaturas(id),
    comerciante_id UUID NOT NULL REFERENCES comerciantes(id),
    tipo VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    numero_destinatario VARCHAR(20) NOT NULL,
    mensagem TEXT NOT NULL,
    data_referencia DATE,
    enviado_em TIMESTAMPTZ,
    erro TEXT,
    criado_em TIMESTAMPTZ NOT NULL,
    atualizado_em TIMESTAMPTZ NOT NULL,
    versao_entidade BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_notificacoes_whatsapp_assinatura_tipo
    ON notificacoes_whatsapp_assinatura(assinatura_id, tipo);

CREATE UNIQUE INDEX uk_notificacoes_whatsapp_diarias
    ON notificacoes_whatsapp_assinatura(assinatura_id, tipo, data_referencia)
    WHERE data_referencia IS NOT NULL;
