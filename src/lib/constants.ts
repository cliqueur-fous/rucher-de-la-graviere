// Contenu du site. Typographie française :   = espace insécable,   = espace fine insécable.

export const SITE_CONFIG = {
  name: 'Le Rucher de la Gravière',
  tagline: 'Miel artisanal de Condé-en-Brie',
  description:
    'Apiculteurs passionnés à Condé-en-Brie dans l’Aisne. Miel de tournesols, de fleurs, pain d’épices, nougat et nougatine. Vente sur les marchés et en direct.',
  url: 'https://lerucherdelagraviere.fr',
  phone: '06 51 97 72 22',
  phoneHref: 'tel:+33651977222',
  address: '3 place de l’Église',
  city: '02330 Condé-en-Brie',
  region: 'Aisne, Hauts-de-France',
  mapsQuery: "3 place de l'Église, 02330 Condé-en-Brie, France",
} as const;

export const NAV_LINKS = [
  { href: '/#histoire', label: 'Notre histoire' },
  { href: '/#produits', label: 'Nos produits' },
  { href: '/#galerie', label: 'Galerie' },
  { href: '/#trouver', label: 'Nous trouver' },
] as const;

export interface Product {
  name: string;
  description: string;
  composition?: string;
  /** Photo du produit lui-même, dans src/assets/images (ex. 'miel-tournesols.jpg'). Sans photo, la carte affiche un motif. */
  image?: string;
  prices: { size: string; price: string }[];
  category: 'miel' | 'gourmandise';
}

export const PRODUCTS: Product[] = [
  {
    name: 'Miel de tournesols',
    description:
      'Onctueux et parfumé, ce miel est récolté en été dans les champs de tournesols de l’Aisne. Idéal pour les tartines.',
    prices: [
      { size: '500 g', price: '7,00 €' },
      { size: '250 g', price: '4,00 €' },
    ],
    category: 'miel',
  },
  {
    name: 'Miel de fleurs',
    description:
      'Un miel toutes fleurs qui capture la diversité du terroir picard. Chaque récolte est unique, au gré des floraisons.',
    image: 'pot-miel.jpg',
    prices: [
      { size: '500 g', price: '7,00 €' },
      { size: '250 g', price: '4,00 €' },
    ],
    category: 'miel',
  },
  {
    name: 'Pain d’épices nature',
    description: 'Moelleux et parfumé, préparé avec notre propre miel.',
    composition: 'Farine 34 %, miel 33 %, lait 33 %, épices',
    prices: [{ size: '1 pièce', price: '4,00 €' }],
    category: 'gourmandise',
  },
  {
    name: 'Pain d’épices orange',
    description: 'Pain d’épices moelleux, sublimé par des écorces d’orange confites.',
    composition: 'Farine 26 %, miel 26 %, lait 26 %, écorce d’orange confite 22 %, épices',
    prices: [{ size: '1 pièce', price: '4,50 €' }],
    category: 'gourmandise',
  },
  {
    name: 'Nougat au miel',
    description: 'Nougat tendre fait maison avec notre miel, des amandes, noisettes et pistaches.',
    composition:
      'Sucre 40 %, miel 25 %, amandes 19 %, noisettes 7 %, pistaches 7 %, blanc d’œuf 2 %. Poids net : 120 g',
    prices: [{ size: '120 g', price: '4,00 €' }],
    category: 'gourmandise',
  },
  {
    name: 'Nougatine',
    description: 'Croquante et dorée, notre nougatine aux amandes et au miel fond en bouche.',
    composition: 'Sucre 46 %, amandes 38 %, miel 25 %, beurre 1 %. Poids net : 150 g',
    image: 'nougatine.jpg',
    prices: [{ size: '150 g', price: '4,50 €' }],
    category: 'gourmandise',
  },
];

export interface GalleryImage {
  /** Fichier dans src/assets/images */
  file: string;
  alt: string;
  /** Vignette panoramique (2 colonnes) ; sinon carrée */
  wide?: boolean;
  /** Ancrage du recadrage de la vignette (centre par défaut) */
  position?: 'top' | 'bottom';
}

// Ordre pensé pour remplir la grille sans trou, sur 2 comme sur 4 colonnes :
// 1 panoramique, 4 carrées, 3 panoramiques.
export const GALLERY_IMAGES: GalleryImage[] = [
  { file: 'ruches-alignement.jpg', alt: 'Nos ruches alignées au rucher de la Gravière', wide: true },
  { file: 'hero-rucher.jpg', alt: 'Deux apiculteurs au travail sur une ruche' },
  { file: 'abeilles-entree-ruche.jpg', alt: 'Abeilles à l’entrée d’une ruche' },
  { file: 'marche.jpg', alt: 'Notre stand au marché de Condé-en-Brie', position: 'top' },
  { file: 'apiculteur-solo.jpg', alt: 'Apiculteurs retirant un cadre de la ruche' },
  { file: 'apiculteurs-marche.jpg', alt: 'Apiculteurs en route vers les ruches dans le verger', wide: true },
  { file: 'apiculteurs-verger.jpg', alt: 'Apiculteurs du Rucher de la Gravière dans le verger', wide: true },
  { file: 'hero-abeilles.jpg', alt: 'Abeilles sur les cadres d’une ruche', wide: true },
];

export const HISTOIRE = {
  title: 'Notre histoire',
  paragraphs: [
    'Au cœur de Condé-en-Brie, dans l’Aisne, Le Rucher de la Gravière perpétue une tradition apicole familiale. Nos abeilles butinent les tournesols et fleurs sauvages du terroir picard pour produire des miels authentiques.',
    'De la ruche au pot, tout est fait à la main, avec patience et respect des abeilles. Nous récoltons, extrayons et mettons en pot notre miel nous-mêmes, sans intermédiaire ni transformation industrielle.',
    'Retrouvez-nous sur les marchés locaux ou directement chez nous pour découvrir nos miels et gourmandises au miel : pain d’épices, nougat et nougatine, tous préparés avec notre propre récolte.',
  ],
  highlights: [
    'Récolté et mis en pot par nos soins',
    'Sans intermédiaire ni transformation industrielle',
    'Gourmandises préparées avec notre miel',
  ],
} as const;

export interface Market {
  name: string;
  schedule: string;
  location: string;
}

export const MARKETS: Market[] = [
  {
    name: 'Marché de Condé-en-Brie',
    schedule: '2e dimanche du mois, d’avril à octobre',
    location: 'Condé-en-Brie',
  },
];
