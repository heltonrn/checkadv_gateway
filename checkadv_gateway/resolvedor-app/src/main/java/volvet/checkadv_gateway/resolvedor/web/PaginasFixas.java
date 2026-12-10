package volvet.checkadv_gateway.resolvedor.web;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ResponseEntity;

/**
 * As duas únicas páginas que o Resolvedor gera sozinho. HTML fixo, sem script, sem recurso
 * externo e sem nenhum dado da requisição dentro dele.
 */
public final class PaginasFixas {

    private static final String TIPO = "text/html;charset=UTF-8";

    private static final String MODELO = """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <meta name="robots" content="noindex, nofollow">
            <title>%TITULO% · CheckADV</title>
            <style>
            body{margin:0;background:#F6F5F1;color:#221C1E;font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;line-height:1.5}
            main{max-width:520px;margin:0 auto;padding:32px 20px}
            .marca{font-family:Georgia,"Times New Roman",serif;font-weight:600;font-size:22px;margin:0 0 24px}
            .marca span{color:#9B1B30}
            .aviso{background:%FUNDO%;border:2px solid %COR%;border-radius:16px;padding:24px}
            h1{margin:0 0 12px;font-size:22px;line-height:1.3;color:%TEXTO%}
            p{margin:0 0 12px;font-size:16px}
            .forte{font-weight:700;color:%TEXTO%}
            p:last-child{margin-bottom:0}
            </style>
            </head>
            <body>
            <main>
            <p class="marca">Check<span>ADV</span></p>
            <div class="aviso" role="alert">
            <h1>%TITULO%</h1>
            %CORPO%
            </div>
            </main>
            </body>
            </html>
            """;

    private static final byte[] INVALIDO = montar("Código de verificação inválido", "#C2410C", "#FBE7DC", "#8A2E08", """
            <p>Não encontramos uma comunicação para este link. Ele pode estar incompleto, ter sido alterado ou ser falso.</p>
            <p class="forte">Não faça pagamentos nem informe dados pessoais.</p>
            <p>Fale com seu advogado por um telefone ou canal que você já conhecia antes desta mensagem.</p>
            """);

    private static final byte[] INDISPONIVEL = montar("Verificação indisponível no momento", "#B4740E", "#F7ECD9", "#7A4E08", """
            <p>Não foi possível conferir esta comunicação agora. Tente de novo em alguns minutos.</p>
            <p class="forte">Enquanto não conseguir verificar, não faça pagamentos nem informe dados pessoais.</p>
            <p>Se for urgente, fale com seu advogado por um telefone ou canal que você já conhecia antes desta mensagem.</p>
            """);

    private PaginasFixas() {
    }

    /** Mesma resposta para formato inválido, prefixo desconhecido e grupo inativo. */
    public static ResponseEntity<byte[]> invalido() {
        return ResponseEntity.status(404).header("Content-Type", TIPO).body(INVALIDO.clone());
    }

    public static ResponseEntity<byte[]> indisponivel() {
        return ResponseEntity.status(503).header("Content-Type", TIPO).header("Retry-After", "60")
                .body(INDISPONIVEL.clone());
    }

    private static byte[] montar(String titulo, String cor, String fundo, String texto, String corpo) {
        return MODELO.replace("%TITULO%", titulo).replace("%COR%", cor).replace("%FUNDO%", fundo)
                .replace("%TEXTO%", texto).replace("%CORPO%", corpo.strip())
                .getBytes(StandardCharsets.UTF_8);
    }
}
