// Typical foods and the calorie arithmetic.

export const NUTRIENTS = { protein: 'Protein', carbs: 'Carbs', fat: 'Fat', fiber: 'Fiber' };

// name | other names | usual portion in g | per 100 g: kcal, protein, carbs, fat, fiber
const TABLE = `
Egg|ei,eier,eggs|60|143,12.6,0.7,9.5,0
Oats|haferflocken,porridge,oatmeal|60|370,13.5,59,7,10
Muesli|müsli,granola|60|400,9,64,11,7
Cornflakes|cereal|40|378,7,84,0.9,3
Bread, mixed|brot,mischbrot,toast,bread|50|245,7,47,1.5,5
Wholemeal bread|vollkornbrot|50|215,7.5,39,1.5,8
Roll|brötchen,semmel,bun|60|275,9,55,1.6,3
Pretzel|breze,brezel,laugenbrezel|85|290,8,56,3.5,3
Croissant||60|405,8,45,21,2.5
Butter||10|740,0.7,0.6,82,0
Nutella|nuss-nougat-creme,schokocreme,chocolate spread|20|539,6.3,57.5,30.9,3.4
Peanut butter|erdnussbutter|20|600,25,15,50,6
Jam|marmelade,konfitüre|20|250,0.4,60,0.2,1
Honey|honig|20|305,0.4,75,0,0
Cheese, Gouda|käse,gouda,cheese|30|356,25,0,28,0
Mozzarella||125|250,18,1.5,19,0
Feta|schafskäse|50|265,14,2,22,0
Ham|schinken|30|115,20,1,3.5,0
Salami|wurst|25|370,20,1,32,0
Milk|milch|250|64,3.4,4.8,3.5,0
Oat milk|hafermilch,haferdrink|250|45,0.8,7,1.4,0.8
Yoghurt, plain|joghurt,naturjoghurt,yogurt|150|65,3.8,5,3.5,0
Skyr||150|63,11,4,0.2,0
Low-fat quark|magerquark,quark|250|67,12,4,0.2,0
Protein shake|proteinshake,eiweißshake,whey|330|50,8,3,0.6,0
Protein bar|proteinriegel,eiweißriegel|50|360,35,32,11,6
Chicken breast|hähnchen,hähnchenbrust,chicken,huhn|150|158,30,0,3.6,0
Turkey breast|pute,putenbrust,turkey|150|145,29,0,2.5,0
Beef steak|steak,rindersteak,beef|200|190,27,0,9,0
Minced beef|hackfleisch,hack,mince|125|240,20,0,17.5,0
Schnitzel||180|230,17,15,11,1
Sausage|bratwurst,würstchen,currywurst|150|290,13,2,25,0
Meatballs|frikadellen,bulette,köfte|125|235,17,8,15,1
Salmon|lachs|125|206,22,0,13,0
Tuna, canned|thunfisch,tuna|130|113,26,0,0.8,0
Fish fingers|fischstäbchen|150|210,13,19,9,1.2
Tofu||125|130,14,2,8,1
Rice, cooked|reis,rice|200|130,2.7,28,0.3,0.4
Pasta, cooked|nudeln,spaghetti,noodles,penne,pasta|250|155,5.8,30,0.9,1.8
Pasta with tomato sauce|nudeln mit tomatensoße|400|115,3.8,20,2,1.8
Spaghetti Bolognese|bolognese,bolo|400|140,7.5,16,5,1.5
Lasagne|lasagna|350|145,8,12,7.5,1.2
Potatoes, boiled|kartoffeln,kartoffel,potato,potatoes|250|78,2,17,0.1,1.8
Mashed potatoes|kartoffelbrei,kartoffelpüree|250|95,2,14,3.5,1.5
Fries|pommes,french fries,chips|150|300,3.5,38,15,3.5
Pizza Margherita|pizza,margherita|350|240,10,31,8.5,2
Pizza Salami|salamipizza|360|265,11.5,29,11.5,2
Döner|döner kebab,kebab,doner|400|190,11,18,8,1.5
Dürüm|yufka,wrap|400|195,10.5,19,8.5,1.7
Burger|hamburger,cheeseburger|220|250,13,22,12,1.4
Chicken nuggets|nuggets|120|260,15,17,15,1
Sushi|maki|250|145,5,27,1.8,0.8
Fried noodles|asianudeln,gebratene nudeln|400|160,5.5,22,5.5,1.6
Curry with rice|curry|450|130,6,17,4.2,1.3
Lentil stew|linseneintopf,linsen,lentils|400|85,5,11,2,3.5
Soup, vegetable|suppe,gemüsesuppe,soup|350|35,1.2,5.5,0.9,1.3
Falafel||120|300,12,28,15,7
Hummus||50|270,7.5,14,20,6
Omelette|omelett,rührei,scrambled eggs|150|170,11.5,1,13.5,0
Pancakes|pfannkuchen|200|210,7,27,8,1
Salad, mixed|salat,gemischter salat,salad|200|30,1.5,3.5,1,1.8
Tomato|tomate,tomaten,tomatoes|100|18,0.9,2.7,0.2,1.2
Cucumber|gurke|100|13,0.6,2,0.2,0.7
Pepper|paprika|150|32,1,6,0.3,2.1
Carrots|karotten,karotte,möhren,carrot|100|39,0.9,7,0.2,3
Broccoli|brokkoli|200|34,3.3,3,0.3,3
Beans, kidney|bohnen,kidneybohnen,beans|125|105,7.5,14,0.6,7
Chickpeas|kichererbsen|125|125,7,17,2.3,6
Sweetcorn|mais|100|85,3,16,1.3,2.5
Avocado||100|160,2,2,15,6.5
Apple|apfel,äpfel,apples|150|54,0.3,12,0.2,2.2
Banana|banane,bananen,bananas|120|90,1.1,20,0.3,2
Orange|orangen|150|47,1,9,0.2,2.2
Berries|beeren,blaubeeren,erdbeeren,strawberries,blueberries|125|42,0.8,7,0.4,3
Grapes|trauben,weintrauben|125|70,0.7,16,0.3,1.5
Nuts, mixed|nüsse,nuts,cashews,walnüsse|30|610,18,14,53,7
Almonds|mandeln|30|590,21,6,51,12
Dark chocolate|zartbitterschokolade|25|540,7,46,35,11
Chocolate, milk|schokolade,chocolate,milka|25|535,7,58,30,2
Chocolate bar|snickers,twix,mars,riegel|50|485,7,60,24,1.5
Crisps|chips tüte,kartoffelchips,crisps|50|535,6,51,33,4.5
Popcorn||50|450,9,55,20,10
Biscuits|kekse,cookies,plätzchen,cookie|40|480,6,64,22,2.5
Gummy bears|gummibärchen,haribo|50|343,6.9,77,0.5,0
Ice cream|eis,ice cream|100|200,3.5,24,10,0.7
Cake|kuchen|100|350,5,45,17,1.3
Christmas stollen|stollen,christstollen|80|400,6,50,20,2.5
Gingerbread|lebkuchen|45|390,6,66,11,3
Orange juice|orangensaft,saft,juice|250|44,0.7,9.5,0.2,0.2
Apple spritzer|apfelschorle|330|25,0.1,6,0,0
Cola|coke,limo,limonade|330|42,0,10.6,0,0
Energy drink|red bull,monster|250|46,0,11,0,0
Coffee with milk|kaffee,coffee,cappuccino,latte|200|30,1.6,2.4,1.6,0
Cocoa|kakao,hot chocolate|250|80,3.5,11,2.7,0.6
Olive oil|öl,olivenöl,oil|10|884,0,0,100,0
Ketchup||20|102,1.2,23,0.1,0.8
Mayonnaise|mayo|20|690,1.2,2.5,75,0`;

export const FOODS = TABLE.trim().split('\n').map((line) => {
  const [name, others, grams, values] = line.split('|');
  const [kcal, protein, carbs, fat, fiber] = values.split(',').map(Number);
  const names = [name, ...name.split(', ').slice(0, 1), ...others.split(',')].filter(Boolean).map((n) => n.toLowerCase());
  return { name, names, grams: Number(grams), per100: { kcal, protein, carbs, fat, fiber } };
});

// Exact names first, then beginnings, then a match anywhere.
export function findFoods(query, foods = FOODS) {
  const q = query.trim().toLowerCase();
  if (q.length < 2) return [];
  const score = (food) => Math.max(...food.names.map((n) =>
    n === q ? 4 : n.startsWith(q) ? 3 : n.split(/[\s,-]+/).some((w) => w.startsWith(q)) ? 2 : q.length > 3 && n.includes(q) ? 1 : 0));
  return foods.map((food) => [score(food), food]).filter(([s]) => s).sort((a, b) => b[0] - a[0]).map(([, food]) => food);
}

// Counts single-letter mistakes between two words.
function mistakes(a, b) {
  let row = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    const next = [i];
    for (let j = 1; j <= b.length; j++) next[j] = Math.min(next[j - 1] + 1, row[j] + 1, row[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    row = next;
  }
  return row[b.length];
}
export const closeEnough = (a, b) => a === b || (Math.min(a.length, b.length) > 3 && mistakes(a, b) <= (Math.min(a.length, b.length) > 7 ? 2 : 1));

// The food someone most likely meant, even with a typing mistake. Undefined if nothing is close.
export function guessFood(text) {
  const q = text.trim().toLowerCase();
  return FOODS.find((f) => f.names.includes(q)) ?? FOODS.find((f) => f.names.some((n) => closeEnough(n, q)));
}

const round1 = (n) => Math.round(n * 10) / 10;
export function portion(food, grams) {
  const part = (key) => round1(((food.per100[key] ?? 0) * grams) / 100);
  return { name: `${food.name}, ${Math.round(grams)} g`, kcal: Math.round((food.per100.kcal * grams) / 100), protein: part('protein'), carbs: part('carbs'), fat: part('fat'), fiber: part('fiber') };
}

export function totals(meals) {
  const sum = { kcal: 0, protein: 0, carbs: 0, fat: 0, fiber: 0 };
  for (const meal of meals) for (const key in sum) sum[key] += meal[key] ?? 0;
  for (const key in sum) sum[key] = Math.round(sum[key]);
  return sum;
}

// Balance per day: below zero is a deficit. Days without any entry are unknown, not a deficit.
export function balances(meals, need, days) {
  return days.map((day) => {
    const own = meals.filter((m) => m.day === day);
    const eaten = totals(own).kcal;
    return { day, eaten, balance: own.length ? eaten - need : null };
  });
}

/* How much energy a body uses in a day.
   Up to 18: the reference equations for teenagers (Institute of Medicine 2005), which include growth.
   From 19: Mifflin-St Jeor times an activity factor. */
export const ACTIVITY = { low: 'Mostly sitting', some: 'A little active', active: 'Sport several times a week', high: 'Hard training almost daily' };
export function dailyNeed({ age, height, weight, sex, activity }) {
  const level = Object.keys(ACTIVITY).indexOf(activity);
  const forSex = (male) => {
    if (age >= 19) return (10 * weight + 6.25 * height - 5 * age + (male ? 5 : -161)) * [1.2, 1.375, 1.55, 1.725][level];
    const pa = (male ? [1, 1.13, 1.26, 1.42] : [1, 1.16, 1.31, 1.56])[level];
    return male
      ? 88.5 - 61.9 * age + pa * (26.7 * weight + 9.03 * height) + 25
      : 135.3 - 30.8 * age + pa * (10 * weight + 9.34 * height) + 25;
  };
  const need = sex === 'male' ? forSex(true) : sex === 'female' ? forSex(false) : (forSex(true) + forSex(false)) / 2;
  return Math.round(need / 10) * 10;
}
