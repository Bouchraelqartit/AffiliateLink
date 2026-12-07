# Diagramme de classe - Participation

```mermaid
classDiagram
    direction TB

    class Publisher {
        <<profile>>
        Long id
    }

    class Campaign {
        <<offer>>
        Long id
        CampaignStatus status
    }

    class Participation {
        <<affiliate>>
        Long id
        Long publisherId
        Long campaignId
        String code
        boolean active
        Instant createdAt
    }

    Publisher "1" -- "0..*" Participation : possede
    Campaign "1" -- "0..*" Participation : regroupe
```

## Lecture

- Une participation appartient a un seul publisher et une seule campagne.
- Un publisher peut avoir plusieurs participations.
- Une campagne peut avoir plusieurs participations.
- Le couple publisherId/campaignId est unique.
- Publisher et Campaign sont presentes uniquement avec leurs attributs utiles ici.

## Implementation prevue

Les traits representent les relations metier.
Participation conserve publisherId et campaignId.
Les modules communiquent via leurs interfaces publiques.