# Pacotes de cosmeticos (colecoes extras) - 3.2.0

Um pacote adiciona colecoes e itens SEM recompilar o mod. Os cosmeticos sao efeitos de particula criados pelo servidor
(veja README). Este documento descreve o formato real aceito pelo codigo (`cosmetics/Catalog.java`).

## 1. Onde instalar
Cliente (mod Fabric) e servidor Fabric: pasta `config/celularcraft/`. **Servidor Paper/Purpur: pasta `plugins/CelularCraft/`**
(o plugin cria o resto na primeira execucao). O restante do caminho e igual nos tres:
```
<base>/packs/<nome-do-pacote>/pack.json     (obrigatorio)
<base>/packs/<nome-do-pacote>/pack.sig      (opcional: assinatura, secao 4)
<base>/trusted-creators.json                (opcional: lista de criadores confiaveis, secao 4)
<base>/cosmetics.json                       (opcional: limites de desempenho, secao 6)
```
No servidor Paper/Purpur use `/celularcraft reload` para reler `packs/`, `trusted-creators.json` e `cosmetics.json` sem reiniciar
(os clientes precisam reconectar para ver itens novos; o cliente le os pacotes ao iniciar o jogo).
Instale o MESMO pacote no **servidor** (que valida e gera os efeitos) e nos **clientes** (que mostram nome/icone no celular).
O celular compara um resumo (`catd`, SHA-256 dos ids/posicoes/formas) do catalogo do cliente com o do servidor e avisa
"Catalogo difere do servidor (pacotes)" quando nao batem.
Se o pacote estiver SO no cliente, o servidor recusa o item ("Cosmetico desconhecido"). Se estiver SO no servidor, o item equipado por outro jogador continua aparecendo no mundo (os efeitos vem do servidor),
mas some da lista do celular de quem nao o instalou. Reinicie o jogo/servidor depois de mexer em `config/celularcraft/`.
Um exemplo pronto esta em `exemplos/pacote-exemplo/pack.json`.

## 2. Formato do pack.json
```json
{
  "signer": "idcriador",
  "collections": [
    { "id": "minha", "name": "Minha Colecao", "description": "ate 80 letras", "inspired": "tema", "color": "#3B82F6",
      "creator": "Nome do Criador", "fan": true }
  ],
  "items": [
    { "id": "minha_asas", "name": "Asas Azuis", "collection": "minha", "slot": "wings", "shape": "angel",
      "particle": "dust", "color": "#3B82F6", "size": 1.0, "particle2": "end_rod", "color2": "#FFFFFF" }
  ]
}
```
| Campo | Regra |
|---|---|
| `signer` | opcional; id do criador (so `a-z 0-9 _`), usado apenas para a verificacao da secao 4 |
| `collections[].id` | `a-z 0-9 _`, ate 40 caracteres, unico no catalogo todo |
| `collections[].name` | obrigatorio, ate 24 caracteres |
| `collections[].color` | `#RRGGBB` (cor do nome na lista) |
| `collections[].creator` | opcional (ate 40): nome do criador homenageado; so aparece como texto. **Nao concede selo.** |
| `collections[].fan` | opcional (`true`): marca a colecao como **`Fan-made / Nao oficial`** (rotulo mostrado no celular) |
| `items[].id` | `a-z 0-9 _`, ate 40, **unico no catalogo todo** (id repetido ou igual a um item embutido e ignorado) |
| `items[].collection` | id de uma colecao DESTE mesmo arquivo |
| `items[].slot` | `trail` (rastro), `aura`, `halo`, `wings` (asas), `orbit` (orbita), `special` (efeito especial). Um item por posicao fica equipado |
| `items[].shape` | opcional; a **forma** da animacao, valida para a posicao (tabela abaixo). Omitido = `classic`. Forma invalida para a posicao: o item e ignorado |
| `items[].particle2` | opcional; segunda particula (da mesma lista), alternada com `particle` a cada ponto. Desconhecida: item ignorado |
| `items[].color2` | opcional `#RRGGBB`: cor da segunda particula `dust` / do icone |
| `items[].particle` | `dust`, `heart`, `note`, `flame`, `soul_fire_flame`, `end_rod`, `enchant`, `happy_villager`, `snowflake`, `electric_spark`, `glow`, `witch`, `crit`, `soul`, `cherry_leaves`, `firework` |
| `items[].color` | `#RRGGBB`. **So tinge a particula `dust`**; nas demais, a cor e a do proprio jogo e `color` so muda o icone do item no celular |
| `items[].size` | so para `dust`: 0.5 a 2 (padrao 1) |

Formas validas por posicao (todas emitem exatamente o custo de particulas da posicao, secao 6):

| Posicao | Formas |
|---|---|
| `trail` | classic, spiral, zigzag, stars, ribbon |
| `aura` | classic, pillar, pulse, embers, cocoon |
| `halo` | classic, crown, double, star, tilted |
| `wings` | classic, bat, angel, butterfly, shard, flame |
| `orbit` | classic, helix, tilted, comet, figure8 |
| `special` | helix, nova, rain, portal, vortex, meteor |

Limites: `pack.json` ate 256 KB, ate 200 itens por pacote e 600 itens no total. Item/colecao invalida e ignorado e o motivo vai para o log
(`latest.log`, procure por "ignorado"). Um pacote com JSON quebrado e ignorado por inteiro; o resto do catalogo nao e afetado.
Itens de pacote usam um icone quadrado colorido com a inicial do nome (pacotes nao trazem texturas).

## 3. Como adicionar uma colecao nova (passo a passo)
1. Copie `exemplos/pacote-exemplo` para `config/celularcraft/packs/minha-colecao` (no Paper: `plugins/CelularCraft/packs/minha-colecao`).
2. Edite `collections` e `items` (ids novos, unicos).
3. Copie a pasta para o servidor e para os clientes e reinicie.
4. Abra o celular > Cosmeticos: a colecao aparece marcada **Personalizado**.

## 4. Selo "Oficial" (verificacao por assinatura)
Regra: **so aparece "Oficial" quando a assinatura digital do pacote confere com uma chave que VOCE colocou na lista de confianca.**
Texto escrito dentro do pacote (`authorization`, `official`, `signer`, nome de criador) nunca concede o selo.
Todo o resto aparece como **Personalizado (nao verificado)** ou, com `"fan": true`, **`Fan-made / Nao oficial`**.
Colecao SEM assinatura verificada cujo nome, descricao ou `creator` sugira selo oficial (ex.: "Oficial", "Official")
e **ignorada** (os textos "nao oficial" / "unofficial" sao permitidos).

Como funciona: o criador assina os bytes exatos do `pack.json` com uma chave Ed25519 e entrega `pack.sig`. Quem instala
adiciona a chave PUBLICA do criador em `trusted-creators.json` (so faca isso depois de confirmar com o criador, por um canal
confiavel, que a chave e dele). Alterar 1 byte do `pack.json` invalida a assinatura. A verificacao roda em cada lado
(servidor e cliente) com a lista de confianca daquele lado.

Comandos (OpenSSL 3, testados no ambiente de desenvolvimento, veja `TESTES.md`):
```bash
# CRIADOR (uma vez): gera a chave. Guarde chave.pem em segredo.
openssl genpkey -algorithm ed25519 -out chave.pem
# CRIADOR: chave publica em base64 (entregue ao servidor/jogadores)
openssl pkey -in chave.pem -pubout -outform DER | base64 -w0
# CRIADOR: sempre que mudar o pack.json, assine de novo
openssl pkeyutl -sign -rawin -inkey chave.pem -in pack.json | base64 -w0 > pack.sig
```
`config/celularcraft/trusted-creators.json` (de quem instala):
```json
{ "creators": [ { "id": "idcriador", "name": "Nome do Criador", "publicKey": "<base64 da chave publica>" } ] }
```
O `id` precisa ser igual ao `signer` do `pack.json`. Se a lista estiver ausente ou ilegivel, nenhum pacote e Oficial.

## 5. Conteudo de terceiros
So publique colecoes de um criador com a autorizacao dele. Sem autorizacao, nao use nome, logo, skin ou arte do criador e nao
apresente a colecao como oficial. As colecoes embutidas do mod sao originais. As tres colecoes de **fas** (Judelow, Wemmbu, Sharpness) sao **visuais originais
criados para este mod** (paleta e formas proprias), apenas *inspirados em* esses criadores, sem usar skins, logos, marcas ou arte
deles, e rotuladas **`Fan-made / Nao oficial`**. Nao ha vinculo, aprovacao nem autorizacao dos criadores. Para virar "Oficial" a
colecao teria de ser entregue em pacote assinado pelo proprio criador e o administrador colocar a chave dele em `trusted-creators.json`.
**Como adicionar outro criador sem recompilar:** crie um pacote com `creator`, `fan: true`, formas diferentes por posicao (secao 2) e
instale no servidor e nos clientes. Para mudar o tema de uma das tres colecoes embutidas, crie um pacote novo com outro `id`: ids embutidos nao podem ser repetidos.

## 6. Limites de desempenho (servidor)
Cada particula vira um pacote para cada jogador proximo. `cosmetics.json` (opcional, na pasta base da secao 1):
```json
{ "stepTicks": 4, "maxPointsPerPlayer": 32, "maxPointsPerStep": 300 }
```
- `stepTicks` (2-40): intervalo entre passos de animacao. Maior = menos particulas por segundo.
- `maxPointsPerPlayer` (0-60): teto por jogador por passo; itens inteiros sao pulados por prioridade (asas, halo, especial, orbita, aura, rastro). 32 = as seis posicoes equipadas.
- `maxPointsPerStep` (0-5000): teto de todos os jogadores juntos por passo; o excedente e adiado e os jogadores se revezam.
- 0 em qualquer teto desliga os efeitos. Valores fora da faixa sao corrigidos; cada jogador ainda pode desligar os proprios efeitos em Cosmeticos > "Efeitos".
Custo por item em particulas: asas 12, halo 6, especial 6, aura 3, orbita 3, rastro 2 (total 32).
