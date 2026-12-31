# Especificação Mestre — Notas (App Completo)

> Documento consolidado de arquitetura, produto, contratos de arquivo e design do aplicativo completo para Android (foco no **Galaxy S25 FE**), sem restrições de MVP.

---

## 1. Visão Geral e Princípios Fundamentais

* **Nome do app:** Notas
* **Application ID / Namespace:** `com.notas.offline`
* **Plataforma e stack:** Android nativo (**Kotlin + Jetpack Compose**), projetado para o **Galaxy S25 FE** (com suporte natural a tela dividida e modo DeX).
* **Sistema de Design:** **Material Design 3 Expressive** (movimento fluido, formas orgânicas/dinâmicas, barra inferior flutuante, grupos de botões expressivos, tipografia com hierarquia forte e cores semânticas para estados de integridade).
* **Arquitetura *local-first*:** Acesso direto à pasta escolhida pelo usuário via **Storage Access Framework (SAF)**, sem servidor próprio e sem aprisionamento de dados.
* **Princípio de Sobrevivência de Dados:** Todo o conhecimento deve permanecer legível por humanos e acessível pelo *Meus Arquivos* da Samsung ou por um PC, mesmo sem o aplicativo instalado.
* **Fonte única da verdade:** Os arquivos em disco são a fonte da verdade. Qualquer banco de dados, índice de busca ou cache em `_sistema/` é estritamente derivável e reconstruível.

---

## 2. Estrutura de Diretórios e Convenções

### 2.1 Hierarquia na raiz das notas
* `caixa-de-entrada/` — capturas rápidas e itens ainda sem triagem.
* `itens/` — subpastas individuais para itens com mídia ou anexos, contendo:
  * `nota.md` (conteúdo principal em Markdown).
  * Arquivos originais intactos (PDFs, fotos, vídeos, áudios).
  * `meta.json` (metadados estruturados e identidade estável).
  * `derivados/` (subpasta com `ocr.txt`, miniaturas e recortes gerados).
* `notas/` — notas puramente textuais que não exigem subpasta própria.
* `lixeira/` — itens removidos pelo app (com aviso e checagem prévia de referências ativas antes da exclusão).
* `_sistema/` — índice de busca, cache do grafo, logs de auditoria (`_sistema/logs/`) e templates personalizados (`_sistema/templates/`). **Nunca** é a única cópia de um dado do usuário.
* `.nomedia` — arquivo vazio que mantém as fotos e os vídeos das notas fora da galeria do celular.
* **Pasta separada de backups:** Diretório externo e isolado, escolhido via SAF fora da raiz ativa das notas, dedicado exclusivamente aos pacotes `.zip` semanais.

### 2.2 Convenções de nomenclatura
* **Delimitador `--`:** Dois traços seguidos separam o nome base (que pode conter hífens simples `-`) de sufixos como data, versão ou contexto.
  * Exemplos: `geladeira-brastemp--2026-03-10`, `notas-backup--2026-12-20.zip`, `reconciliacao--2026-12-20.jsonl`.
  * Datas sempre no formato `aaaa-mm-dd` para garantir ordenação cronológica natural.
* **Identidade estável:** Cada item e cada anexo possui um ID interno persistente (`itm_...`, `att_...`), pareado com rótulo legível e pista de contingência (`ultimo_nome_conhecido`).
* **Reconstrução:** Caso `_sistema/` seja apagado ou corrompido, o app reconstrói todo o índice e o grafo a partir dos arquivos em disco.

---

## 3. Contratos Técnicos de Arquivo

### 3.1 `meta.json` (identidade + templates)
```json
{
  "id": "itm_01j8x9k2m4n6p8q0r2s4t6v8w0",
  "tipo": "manual",
  "titulo": "Geladeira Brastemp Frost Free",
  "ultimo_nome_conhecido": "geladeira-brastemp--2026-03-10",
  "criado_em": "2026-03-10T14:20:00-03:00",
  "atualizado_em": "2026-12-20T09:00:00-03:00",
  "tags": ["cozinha", "garantia"],
  "privado": false,
  "campos": {
    "marca": "Brastemp",
    "modelo": "BRM44HK",
    "serie": "SN-000000",
    "compra_data": "2026-03-10",
    "garantia_ate": "2027-03-10",
    "local_fisico": "Cozinha"
  }
}
```
* Para `tipo: "receita"`, `campos` armazena `porcoes`, `tempo_minutos` e `origem_url`.
* Se o usuário editar frontmatter diretamente em `nota.md` fora do app, a reconciliação prioriza o campo mais recente e registra divergência caso haja conflito.

### 3.2 Links internos com recorte/contexto
Referências carregam ID interno + texto legível, com recorte opcional no final:
```text
[[itm_01j8x9k2m4n6p8q0r2s4t6v8w0|Manual Geladeira Brastemp#pag=14]]
[[itm_01j8x9k2m4n6p8q0r2s4t6v8w0|Manual Geladeira Brastemp#sec=codigos-de-erro]]
[[att_01j8x9k2m4n6p8q0r2s4t6v8w1|Video troca filtro#t=01m25s]]
```
* **Fallback seguro:** Se a página, seção ou trecho deixar de existir após edição externa, o link abre o arquivo inteiro e sinaliza o recorte em Pendências.
* **Links quebrados:** Exibidos como chips de alerta com ações rápidas (*relinkar*, *localizar* ou *desvincular*).

### 3.3 `manifesto.sha256` (raiz interna do `.zip` de backup)
Formato compatível com utilitários padrão de linha de comando:
```text
<sha256_hex_lowercase>  caixa-de-entrada/captura--2026-12-20.md
<sha256_hex_lowercase>  itens/geladeira-brastemp--2026-03-10/nota.md
<sha256_hex_lowercase>  itens/geladeira-brastemp--2026-03-10/meta.json
<sha256_hex_lowercase>  itens/geladeira-brastemp--2026-03-10/derivados/ocr.txt
```

### 3.4 Logs de auditoria (`_sistema/logs/reconciliacao--aaaa-mm-dd.jsonl`)
Cada linha JSON registra:
* `timestamp`
* `tipo_conflito` (`id_duplicado` | `texto_divergente` | `midia_divergente` | `manifesto`)
* `alvo_id`
* `caminhos`
* `estado` (`pendente` | `resolvido`)
* `decisao`

---

## 4. Motor de Reconciliação e Tratamento de Conflitos

### 4.1 Detecção em 3 camadas
Ao varrer a raiz das notas em busca de alterações externas (*Meus Arquivos*, PC ou cópias manuais):
1. **ID estável intacto:** Atualiza automaticamente o caminho atual e `ultimo_nome_conhecido`.
2. **Assinatura de conteúdo (hash + tamanho):** Cruza arquivos movidos/renomeados sem metadado atualizado para sugerir vínculo com o item original.
3. **Heurística de nome e vizinhança:** Para arquivos novos jogados manualmente, cruza data, extensão, delimitador `--` e pasta pai para propor correspondência.

* **Movimentação entre áreas:** Mover itens entre `caixa-de-entrada/`, `itens/` e `notas/` preserva os links existentes.
* **Operação não destrutiva:** A varredura **nunca** apaga nem sobrescreve arquivos sozinha.

### 4.2 Fluxo de resolução de conflitos
Tipos monitorados: **ID duplicado**, **texto divergente (`nota.md`)**, **mídia/anexo divergente** e **manifesto vs. conteúdo**.

* **Bloqueio ao abrir:** Ao tentar acessar uma nota ou item em conflito (`estado: pendente`), o app abre imediatamente a **tela de resolução**:
  * **Para texto (`nota.md`):** Comparação lado a lado ou por blocos (*Manter A*, *Manter B* ou *Mesclar em nova nota*, mantendo a outra arquivada).
  * **Para pastas/mídia:** Escolher a fonte oficial e rebaixar a outra para cópia de segurança (nunca deletar de imediato).
* **Opção "Deixar para depois":** Permite fechar a tela de resolução sem decidir na hora. O item permanece sinalizado e a tela de resolução volta a abrir na próxima tentativa de acesso.
* **Centralização de pendências:** Todo conflito adiado aparece listado no **Painel de Pendências & Reconciliação** e destacado visualmente no grafo local.
* **Auditoria:** Toda decisão tomada é registrada em `_sistema/logs/`.

---

## 5. Grafo de Links

* **Nós:** Itens (`itens/`), notas (`notas/`), capturas (`caixa-de-entrada/`), anexos relevantes e referências externas.
* **Arestas:** Referência direta, contexto/recorte opcional (página, seção, timestamp) e derivação automática (original ↔ `ocr.txt` / recortes em `derivados/`).
* **Visualização:** Grafo local, na leitura, com 1–2 graus ao redor do item aberto. Destaca **conflitos pendentes**, **links quebrados** e **arquivos órfãos**. O mapa global foi retirado em 24/12/2026.

---

## 6. Templates por Tipo de Item e Captura

> **Nota de decisão:** O template *Jogos* foi removido do escopo. Itens sobre jogos podem ser salvos normalmente como notas/itens genéricos com tags.

Os templates são esqueletos Markdown + campos estruturados leves em `meta.json`/frontmatter (podem ser aplicados posteriormente sem apagar conteúdo existente). Modelos próprios podem ser salvos em `_sistema/templates/`.

### 6.1 Receita (`tipo: receita`)
* **Seções sugeridas:** Rendimento/tempo, Ingredientes (checklists), Modo de preparo, Substituições e Observações de bancada.
* **Metadados:** `porcoes`, `tempo_minutos`, `origem_url`, `tags`.
* **Recursos de UI:** Escalonamento dinâmico de porções na leitura (sem reescrever `nota.md`), **Modo cozinha** (tela ativa + fonte grande + checklists persistentes).

### 6.2 Manual (`tipo: manual`)
* **Seções sugeridas:** Resumo do equipamento, Peças/consumíveis, Procedimentos críticos, Códigos de erro e Histórico de manutenção.
* **Metadados:** `marca`, `modelo`, `serie`, `compra_data`, `garantia_ate`, `local_fisico`.
* **Recursos de UI:** Vínculo direto com PDF original e foto da etiqueta (`derivados/ocr.txt`), links com recorte de página e alerta de vencimento de garantia/filtro.

### 6.3 Fluxo de captura, OCR e enriquecimento
* **Share Sheet:** *Bottom sheet* com pré-preenchimento e saída em 1 toque para `caixa-de-entrada/` ou *Salvar e abrir*.
* **Scanner e OCR:** Captura preservando o arquivo original; fila não bloqueante com OCR local imediato, extração de texto de PDFs, geração de miniaturas/recortes em `derivados/` e opção de melhoria online em lote via Wi-Fi.
* **Mídia assistida:** Notas de voz transcritas, capturas em sequência e metadados automáticos de origem (domínio, data, dimensões).
* **Triagem:** Mover de `caixa-de-entrada/` para `itens/` ou `notas/`, ou enviar para `lixeira/` com checagem de vínculos ativos.

---

## 7. Leitura, Editor e Busca Avançada

### 7.1 Leitura e edição
* **Leitura:** Checklists interativos, OCR colapsável, *backlinks* ("referenciado em"), lista de anexos da pasta e distinção visual entre links internos e externos.
* **Editor:** Modo foco, prévia lado a lado em telas largas/DeX, copiar/colar de mídia e inserção rápida de links via `[[` ou `+ Link` (inline ou cartão).
* **Privacidade seletiva:** Camada opcional de cofre/criptografia apenas para itens marcados com `privado: true`, mantendo o restante das notas em texto aberto.

### 7.2 Busca avançada (offline e reconstruível)
* **Escopo e localização:** `pasta:itens`, `pasta:notas`, `pasta:caixa-de-entrada`, `pasta:lixeira`, `conflito:sim`.
* **Tipo e metadados:** `tipo:receita`, `tipo:manual`, `garantia<aaaa-mm-dd`, `tag:...`.
* **Separação de fontes:** Pesquisa distinta entre **texto autoral (`nota.md`)** e **texto extraído (`ocr.txt` / PDF)**.
* **Saúde e conexões:** `sem-anexo`, `orfao`, `link-quebrado`, `com-video`.
* **Usabilidade:** Chips rápidos táteis abaixo da barra (*Tudo*, *Receitas*, *Manuais*, *Com OCR*), trechos com contexto indicando a origem do *match* e atalhos de **buscas salvas**.

---

## 8. Backup, Retenção e Integridade

* **Cadência e lembrete:** Backup **manual semanal**, com notificação local recorrente (*Fazer backup agora*, *Adiar*, *Dispensar*).
* **Local de armazenamento:** **Pasta separada** escolhida via SAF, isolada da árvore ativa das notas.
* **Política de retenção:** **Nunca apagar backups automaticamente.** Todos os arquivos `notas-backup--aaaa-mm-dd.zip` permanecem salvos até remoção manual pelo usuário.
* **Formato e escrita atômica:** Arquivo único `.zip` contendo toda a estrutura das notas + `manifesto.sha256` na raiz interna. Gravado primeiro como `.tmp`, validado e só então renomeado para o `.zip` final; o lembrete semanal só é concluído após a validação.
* **Fluxo de importação e restauração:**
  1. Localiza `manifesto.sha256` e recalcula o hash SHA-256 de cada arquivo **antes** de tocar na pasta ativa das notas.
  2. **Tudo confere:** Restaura arquivos, reconstrói `_sistema/` se necessário e exibe resumo.
  3. **Divergência de hash:** Bloqueia substituição automática, lista arquivos afetados e oferece **Cancelar** ou **Modo recuperação** (extrair apenas arquivos íntegros em pasta separada).
  4. **ZIP sem `manifesto.sha256`:** Exibe alerta de ausência de conferência por hash e exige confirmação explícita.

---

## 9. UI/UX e Navegação (Galaxy S25 FE — MD3 Expressive)

* **Barra inferior flutuante (alcance do polegar):**
  1. **Entrada:** Só a `caixa-de-entrada/`, com contador e seleção para triagem. O app abre aqui.
  2. **Notas / Busca:** Busca avançada, chips rápidos, buscas salvas e filtros.
  3. **Pendências:** Contador e lista de conflitos adiados, links quebrados, hashes divergentes e itens órfãos.
  4. **Ajustes / Backup:** Pasta das notas (SAF), pasta isolada de backups, histórico de `.zip` e status do índice em `_sistema/`.
* **Ação flutuante de captura:** Foto/scanner, nota de voz ou nova nota.

---

## 10. Arquitetura Modular e Ordem de Implementação

### 10.1 Módulos Gradle
| Módulo | Responsabilidade principal | Relação com a fonte da verdade |
| :--- | :--- | :--- |
| `:core:saf` | Permissões persistentes, leitura/escrita atômica (`.tmp` → rename), listagem | Lê/escreve direto na raiz das notas e na pasta separada de backups |
| `:core:sync-reconcile` | Varredura em 3 camadas, detecção de conflitos, fila de pendências, auditoria | Cruza disco com cache em `_sistema/`; nunca apaga sozinho |
| `:core:index-graph` | Parser de `nota.md`/`meta.json`/links com recorte, FTS/filtros, grafo | 100% reconstruível a partir dos arquivos |
| `:feature:capture-ocr` | Share Sheet, scanner, fila de OCR local + melhoria online no Wi-Fi, `derivados/` | Preserva originais intactos |
| `:feature:editor-reader` | Templates (`receita`, `manual`), escalonador de porções, checklists, cofre | Escreve `.md` + `meta.json` com bloqueio em conflitos |
| `:feature:backup` | `notas-backup--aaaa-mm-dd.zip` + `manifesto.sha256`, lembrete, recuperação | Nunca apaga backups automaticamente |

### 10.2 Sequência recomendada de desenvolvimento
1. **Fundação SAF + escrita atômica + parser de `meta.json`/links.**
2. **Motor de reconciliação + tela de conflito adiável + painel de pendências.**
3. **Captura (Share Sheet/scanner) + fila de OCR/derivados + templates `receita` e `manual`.**
4. **Busca avançada + grafo local.**
5. **Backup semanal com `manifesto.sha256` + importação com modo de recuperação.**