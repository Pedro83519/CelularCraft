# Pacotes de cosmeticos (colecoes extras)

Um pacote adiciona colecoes e itens SEM recompilar o mod. Os cosmeticos sao efeitos de particula criados pelo servidor
(veja README). Este documento descreve o formato real aceito pelo codigo (`cosmetics/Catalog.java`).

## 1. Onde instalar
```
config/celularcraft/packs/<nome-do-pacote>/pack.json     (obrigatorio)
config/celularcraft/packs/<nome-do-pacote>/pack.sig      (opcional: assinatura, secao 4)
config/celularcraft/trusted-creators.json                (opcional: lista de criadores confiaveis, secao 4)
config/celularcraft/cosmetics.json                       (opcional: limites de desempenho, secao 6)
```
Instale o MESMO pacote no **servidor** (que valida e gera os efeitos) e nos **clientes** (que mostram nome/icone no celular).
Se o pacote estiver SO no cliente, o servidor recusa o item ("Cosmetico desconhecido"). Se estiver SO no servidor, o item equipado por outro jogador continua aparecendo no mundo (os efeitos vem do servidor),
mas some da lista do celular de quem nao o instalou. Reinicie o jogo/servidor depois de mexer em `config/celularcraft/`.
Um exemplo pronto esta em `exemplos/pacote-exemplo/pack.json`.

## 2. Formato do pack.json
```json
{
  "signer": "idcriador",
  "collections": [
    { "id": "minha", "name": "Minha Colecao", "description": "ate 80 letras", "inspired": "tema", "color": "#3B82F6" }
  ],
  "items": [
    { "id": "minha_asas", "name": "Asas Azuis", "collection": "minha", "slot": "wings",
      "particle": "dust", "color": "#3B82F6", "size": 1.0 }
  ]
}
```
| Campo | Regra |
|---|---|
| `signer` | opcional; id do criador (so `a-z 0-9 _`), usado apenas para a verificacao da secao 4 |
| `collections[].id` | `a-z 0-9 _`, ate 40 caracteres, unico no catalogo todo |
| `collections[].name` | obrigatorio, ate 24 caracteres |
| `collections[].color` | `#RRGGBB` (cor do nome na lista) |
| `items[].id` | `a-z 0-9 _`, ate 40, **unico no catalogo todo** (id repetido ou igual a um item embutido e ignorado) |
| `items[].collection` | id de uma colecao DESTE mesmo arquivo |
| `items[].slot` | `trail` (rastro), `aura`, `halo`, `wings` (asas), `orbit` (orbita). Um item por posicao fica equipado |
| `items[].particle` | `dust`, `heart`, `note`, `flame`, `soul_fire_flame`, `end_rod`, `enchant`, `happy_villager`, `snowflake`, `electric_spark`, `glow`, `witch`, `crit`, `soul`, `cherry_leaves`, `firework` |
| `items[].color` | `#RRGGBB`. **So tinge a particula `dust`**; nas demais, a cor e a do proprio jogo e `color` so muda o icone do item no celular |
| `items[].size` | so para `dust`: 0.5 a 2 (padrao 1) |

Limites: `pack.json` ate 256 KB, ate 200 itens por pacote e 600 itens no total. Item/colecao invalida e ignorado e o motivo vai para o log
(`latest.log`, procure por "ignorado"). Um pacote com JSON quebrado e ignorado por inteiro; o resto do catalogo nao e afetado.
Itens de pacote usam um icone quadrado colorido com a inicial do nome (pacotes nao trazem texturas).

## 3. Como adicionar uma colecao nova (passo a passo)
1. Copie `exemplos/pacote-exemplo` para `config/celularcraft/packs/minha-colecao`.
2. Edite `collections` e `items` (ids novos, unicos).
3. Copie a pasta para o servidor e para os clientes e reinicie.
4. Abra o celular > Cosmeticos: a colecao aparece marcada **Personalizado**.

## 4. Selo "Oficial" (verificacao por assinatura)
Regra: **so aparece "Oficial" quando a assinatura digital do pacote confere com uma chave que VOCE colocou na lista de confianca.**
Texto escrito dentro do pacote (`authorization`, `official`, `signer`, nome de criador) nunca concede o selo.
Todo o resto aparece como **Personalizado (nao verificado)**.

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
apresente a colecao como oficial. As colecoes embutidas do mod sao originais, "inspiradas em" temas genericos.

## 6. Limites de desempenho (servidor)
Cada particula vira um pacote para cada jogador proximo. `config/celularcraft/cosmetics.json` (opcional):
```json
{ "stepTicks": 4, "maxPointsPerPlayer": 26, "maxPointsPerStep": 300 }
```
- `stepTicks` (2-40): intervalo entre passos de animacao. Maior = menos particulas por segundo.
- `maxPointsPerPlayer` (0-60): teto por jogador por passo; itens inteiros sao pulados por prioridade (asas, halo, orbita, aura, rastro). 26 = tudo equipado.
- `maxPointsPerStep` (0-5000): teto de todos os jogadores juntos por passo; o excedente e adiado e os jogadores se revezam.
- 0 em qualquer teto desliga os efeitos. Valores fora da faixa sao corrigidos; cada jogador ainda pode desligar os proprios efeitos em Cosmeticos > "Efeitos".
Custo por item em particulas: asas 12, halo 6, aura 3, orbita 3, rastro 2.
