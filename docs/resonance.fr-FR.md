[English](gameplay.md#resonance-focus) | [简体中文](gameplay.zh-CN.md#共鸣法器) | Français

# Focalisateur de Résonance

Fabriquez un focalisateur sur un établi. Obtenir une émeraude débloque la recette dans les deux modes d’obtention des contrats. Le focalisateur figure également dans l’onglet créatif « Contrats ».

| Gauche | Centre | Droite |
| --- | --- | --- |
| Vide | Lingot de cuivre | Émeraude |
| Vide | Bâton | Lingot de cuivre |
| Cuir | Vide | Vide |

Utilisez un focalisateur non lié dans le vide ou sur une créature pour le lier à votre personnage. La première utilisation sert uniquement à la liaison. Seul son propriétaire peut ensuite l’utiliser pour accorder une exemption de contrat. Les porte-armures conservent leur interaction habituelle. Les villageois exemptés refusent les nouveaux contrats ainsi que la liaison et le guidage par poupée, tout en conservant leurs échanges existants.

L’exemption protège aussi les créatures contre les éclairs du cristal et du bâton de foudre. Si vous visez directement une créature protégée, un message vous indique que l’exemption a bloqué la frappe. Les dégâts ordinaires et la foudre naturelle suivent leurs règles habituelles.

Quand une créature se transforme en une autre, elle conserve son exemption, l’identité de la personne qui l’a accordée et la date d’expiration. Le délai continue de s’écouler tant qu’un villageois est zombifié. Les petits et les créatures issues d’une division n’héritent pas de l’exemption. Pour les transformations ajoutées par d’autres mods, le transfert dépend de l’événement de conversion de Forge.

Utilisez le focalisateur en vous accroupissant pour retirer une exemption que vous avez appliquée. L’exemption est liée à votre identité de joueur, et non au focalisateur. Si vous perdez celui-ci, liez-en un autre et utilisez-le en vous accroupissant pour retirer cette exemption. Un opérateur peut lever toute exemption avec `/writ exemption clear <target>`. La cible doit être une seule entité vivante. Pour le villageois le plus proche, utilisez `/writ exemption clear @e[type=minecraft:villager,sort=nearest,limit=1]`.

L’application ou le retrait réussi d’un effet déclenche un délai partagé par tous les focalisateurs d’un même joueur. Avec une liste d’effets personnalisée, un message précise si aucun effet n’a pu être appliqué ou retiré. Une seule réussite suffit à déclencher le délai. Par défaut, il est de 100 ticks (5 secondes au rythme normal du jeu). Pour le modifier, fermez le monde ou arrêtez le serveur, modifiez `cooldown_ticks` dans `<monde>/serverconfig/writ-resonance-server.toml`, puis redémarrez. Une valeur de 0 désactive le délai.

La jauge sur l’objet indique le temps de recharge restant. La plage autorisée va de 0 à 6 000 ticks. Pour les nouveaux mondes, placez le fichier de configuration dans `defaultconfigs/`.

Par défaut, le focalisateur est exclu des échanges chaotiques. Consultez le guide en anglais pour [personnaliser les effets](datapacks.md#resonance-focus-effects) ou [modifier les exclusions](datapacks.md#chaos-configuration).
