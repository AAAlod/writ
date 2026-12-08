[English](gameplay.md#resonance-focus) | [简体中文](gameplay.zh-CN.md#共鸣法器) | Français

# Focaliseur de résonance

Fabriquez un focaliseur sur un établi. Obtenir une émeraude débloque la recette dans les deux modes d’obtention des contrats. Le focaliseur figure également dans l’onglet créatif de Writ.

| Gauche | Centre | Droite |
| --- | --- | --- |
| Vide | Lingot de cuivre | Émeraude |
| Vide | Bâton | Lingot de cuivre |
| Cuir | Vide | Vide |

Utilisez un focaliseur non lié dans le vide ou sur une créature pour le lier à votre personnage. Cette première utilisation ne produit aucun effet. Seul son propriétaire peut ensuite l’utiliser pour accorder une exemption de contrat. Les porte-armures conservent leur interaction habituelle. Les villageois exemptés refusent les nouveaux contrats ainsi que la liaison et le guidage par poupée, tout en conservant leurs échanges existants.

L’exemption protège aussi les créatures contre les éclairs du cristal et du bâton de foudre. Les dégâts ordinaires et la foudre naturelle suivent leurs règles habituelles.

Utilisez le focaliseur en vous accroupissant pour retirer une exemption que vous avez appliquée. L’exemption est liée à votre identité de joueur, et non au focaliseur. Si vous perdez celui-ci, liez-en un autre pour retirer cette exemption. Un opérateur peut lever toute exemption avec `/writ exemption clear <target>`.

L’application ou le retrait réussi d’un effet déclenche un délai partagé par tous les focaliseurs d’un même joueur. Par défaut, il est de 100 ticks (5 secondes au rythme normal du jeu). Pour le modifier, fermez le monde ou arrêtez le serveur, modifiez `cooldown_ticks` dans `<monde>/serverconfig/writ-resonance-server.toml`, puis redémarrez. Une valeur de 0 désactive le délai.
