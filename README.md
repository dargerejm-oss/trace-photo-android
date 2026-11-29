# 📍 TRACE PHOTO

## [⬇️ Télécharger l'appli (Android)](https://github.com/dargerejm-oss/trace-photo-android/releases/latest/download/TRACE_PHOTO.apk)

Ouvre ce lien sur ton téléphone Android, puis touche le fichier téléchargé pour l'installer.
Ensuite, l'appli se met à jour toute seule : un bandeau orange apparaît quand une nouvelle version existe.

---

## À quoi ça sert ?

Ton appareil photo ne sait pas où tu es. Ton téléphone, si.
Pendant ta balade, TRACE PHOTO enregistre ton chemin (la « trace »).
Au retour, l'appli copie les photos de la carte dans la galerie du téléphone et ajoute à chacune l'endroit où elle a été prise.

<p>
  <img src="docs/accueil.png" width="260" alt="L'écran d'accueil : un gros bouton pour démarrer la trace, un bouton pour importer les photos">
  <img src="docs/import.png" width="260" alt="Pendant l'import : le temps restant s'affiche">
  <img src="docs/bilan.png" width="260" alt="Le bilan après l'import : photos placées, estimées, sans position">
</p>

## Mode d'emploi en 4 étapes

1. **▶ Démarre la trace** avant de partir : touche le gros bouton vert. Il devient rouge, la trace tourne (même écran éteint).
2. **📷 Prends tes photos** avec ton appareil, comme d'habitude. À la fin, touche ⏹ ARRÊTER.
3. **Importe la carte** : branche le lecteur de carte sur le téléphone et touche « 📷 IMPORTER LES PHOTOS DE LA CARTE ». L'appli indique le temps restant.
4. **C'est fini** : tes photos sont dans la galerie (album « Fuji X-E4 » par défaut), avec leur position et le nom du lieu. Le bilan dit combien ont été placées, estimées, ou sont restées sans position.

**Tu as oublié de démarrer la trace ?** Si tu te déplaces beaucoup sans trace, le téléphone te prévient : touche la notification et la trace démarre (il faut la position « Toujours autoriser »).

<img src="docs/alerte.png" width="260" alt="La notification « Tu as oublié la trace ? »">

**📔 Ton roadbook en un geste** : dans 🧰 Autres outils, touche « Créer mon roadbook ». L'appli fabrique un beau PDF de ton dernier voyage : la carte de tout le voyage, puis pour chaque jour la carte du trajet, les kilomètres, les heures, les étapes et les plus belles photos. Tu peux l'envoyer tout de suite (WhatsApp, mail…), avec le fichier GPX du voyage si tu veux.

<p>
  <img src="docs/roadbook-couverture.png" width="260" alt="Roadbook : la couverture avec la carte du voyage">
  <img src="docs/roadbook-jour.png" width="260" alt="Roadbook : la page d'un jour, carte, chiffres et étapes">
  <img src="docs/roadbook-photos.png" width="260" alt="Roadbook : les plus belles photos du jour">
</p>

Tout le reste (journal de voyage, carte, export GPX pour Lightroom, sauvegarde…) est rangé dans **🧰 Autres outils**, et les réglages dans **⚙ Réglages**.

Rien n'est jamais supprimé sans ton accord : les JPEG ne sont effacés de la carte que si tu le confirmes avec ton empreinte ou ton code, et les RAW ne sont jamais touchés.

## Si ça bloque

- **La trace s'arrête toute seule (Xiaomi)** : touche le message orange sous le gros bouton, ou va dans ⚙ Réglages → « 🔋 Autoriser en arrière-plan ». Sur Xiaomi, active aussi « Démarrage automatique » pour TRACE PHOTO dans les paramètres du téléphone.
- **La position n'est pas « Toujours autoriser »** : ⚙ Réglages → « 📍 Autoriser la position Toujours ». Ouvre « Autorisations » → « Position » → choisis **Toujours autoriser** et **Position précise**.
- **Les photos sont mal placées ou « sans position »** : l'horloge de l'appareil photo n'est sans doute pas à l'heure. ⚙ Réglages → « 🕐 Calibrer l'horloge de l'appareil » : photographie l'écran du téléphone avec l'appareil, choisis la photo, et l'appli calcule le décalage toute seule.
- **Tu as changé de téléphone ou réinstallé l'appli** : tes traces et ton carnet sont sauvegardés automatiquement dans `Documents/TRACE_PHOTO/TRACE_PHOTO_sauvegarde.zip`. Touche « 📥 Restaurer une sauvegarde » et choisis ce fichier.

---

Par JM Dargère · Instagram [@jean_michel_dargere](https://www.instagram.com/jean_michel_dargere/) · Noms de lieux : GeoNames (CC-BY 4.0).
