# HUD Maison

Un habillage vocal pour [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite), pensé pour une tablette murale en paysage.

- Un réacteur lumineux qui suit la voix : bleu à l'écoute, orange pendant la réflexion, bleu clair pendant la réponse.
- La question et la réponse s'écrivent façon code, dans un petit terminal.
- Six relevés de la maison autour. Celui dont parle la réponse s'illumine.

## Installation
1. Kiosk Satellite, **Settings > Plugin Manager**, activer **Enable Plugins**.
2. **Add plugin**, coller l'adresse de ce dépôt, puis **Preview** et **Trust and install**.
3. Activer **HUD Maison** avec son interrupteur.
4. **Voice Satellite > Appearance > Assistant 1 skin** : choisir **HUD Maison**.

Pour revenir en arrière, choisir un autre habillage au même endroit.

## Données
Le module lit un seul capteur Home Assistant (`sensor.jarvis_ecran` par défaut), dont l'état contient 25 champs séparés par `|`. Il ne modifie rien dans Home Assistant, n'ouvre aucune connexion et n'enregistre rien.

## Licences
Code et SDK : Apache-2.0. Polices Chakra Petch et Share Tech Mono : SIL Open Font License, voir `assets/fonts/`.
