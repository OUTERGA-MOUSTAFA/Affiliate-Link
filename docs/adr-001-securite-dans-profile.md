# ADR-001 : Placer la sécurité dans le module `profile`

Statut : Accepté · Date : 2026-12-01

## Contexte
L'API est ouverte : un testeur a publié une offre au nom d'une autre marque
en changeant `advertiserId`, et n'importe qui peut suspendre un profil.
Il faut ajouter une authentification JWT et des autorisations par rôle et
par propriété, en restant conforme à Spring Modulith.
`Profile` (abstraite, JOINED) contient déjà `email` (unique) et `status`.

## Décision
- Pas de modèle `User` : `password` (BCrypt) est ajouté à `Profile`,
  le rôle vient de `getRole()` (Advertiser, Publisher, Admin).
- `Admin extends Profile`.
- Toute la sécurité est dans `profile/internal/security`.
- Seuls `CurrentProfile(id, role)` et `Role` sont publics.
- `offer` lit l'utilisateur courant via `@AuthenticationPrincipal` et
  vérifie la propriété de ses propres données (`OfferSecurity`).

## Alternatives étudiées
| Option                   | Avantages | Inconvénients                    | Verdict |
|--------                  |-----------|---------------                   |---------|
| Sécurité dans `profile`  | ...       | ...                              | Retenue |
| Module `security` séparé | ...       | ...                              | Rejetée |
| Sécurité dans `common`   | ...       | Cycle profile → common → profile | Rejetée |

## Conséquences
Positives : ...
Négatives (limites assumées) : ...
Évolution possible : ...

## Sources
- Spring Security Reference – Architecture : ...
- Spring Modulith – Fundamentals : ...