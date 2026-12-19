# Arquitetura 3.3 (resumo; a base continua em ARQUITETURA-3.2.md)

- `common/` (Java puro + Gson, compartilhado por mod e plugin): `PhoneManager`, protocolo, cosmeticos e agora `looks/PhoneLooks` (catalogo `data/celularcraft/looks/looks.json`, validacao de capas).
- `src/client/java/.../client/`:
  - **Sem Minecraft (testaveis no harness):** `Pix`, `PixFont(+Data)`, `LookArt`, `LookState`, `PhoneSession`, `ScreenFace`, `ScreenAnim`, `PhoneMesh`, `OffHandPose`.
  - **Com Minecraft:** `Looks`, `LiveSession`, `PixTextures`, `ScreenSnapshots`, `ScreenTexture`, `ArmPoseHook`, `HeldPhoneRenderer`, `PhoneScreen`, `mixin/HumanoidModelMixin`.
- Fluxo da tela 3D: `ScreenSnapshots` (estado atual -> `ScreenFace.Model`) -> `ScreenFace` pinta em `Pix` -> `ScreenTexture` envia ao `DynamicTexture` quando ha mudanca -> `HeldPhoneRenderer` desenha o corpo (`PhoneMesh`) com a textura da capa e a tela.
- Fluxo da off hand: `HeldPhones.armBlend` (suave) -> `ArmPoseHook.apply` (Mixin, 3a pessoa) levanta `leftArm`; `OffHandPose` calcula a mao; se o Mixin nao rodar nos ultimos quadros, o renderer usa o celular flutuante.
- Rede: apenas o campo `look` no HELD (ver PROTOCOLO.md secao 9).
- Persistencia do cliente: `config/celularcraft/looks.json`, `session.json`, `client.json`, fotos em `celularcraft/photos/<servidor>/<jogador>/`.
