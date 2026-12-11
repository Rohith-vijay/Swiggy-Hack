// The lines used in the recorded demo (see DEMO.md). Each is sent through the same chat rules as typed text.
const LINES = [
  { who: 'Rohith', text: 'bro the mess dal is cold again 😩' },
  { who: 'Mobina', text: 'yeah mess food is terrible today', note: 'Two low ratings open a window.' },
  { who: 'Mobina', text: '2 biryani please', note: 'Then tap Paneer.' },
  { who: 'Sneha', text: 'the biryani from there is so good btw', note: 'Small talk: the bot stays quiet.' },
  { who: 'Rohith', text: 'get me a chicken biryani no raita' },
  { who: 'Sneha', text: 'can i get a farmhouse pizza?', note: 'Second restaurant: waits for one more.' },
  { who: 'Meghana', text: 'same pizza for me', note: 'Unlocks it.' },
  { who: 'Sai Teja', text: 'i want a paneer tikka roll', note: 'A third restaurant waits for one more person, like the second.' },
  { who: 'Pooja', text: 'count me in, add a chicken 65 and a coke' },
  { who: 'Mobina', text: 'how much do I pay?', note: 'Next: neighbours, cutoff, pay and collect on the right.' },
  { who: 'Sai Teja', text: 'anyone up for rolls at 10?', note: 'After collecting: a second, late-night window.' },
  { who: 'Sai Teja', text: 'paneer tikka roll for me' },
  { who: 'Pooja', text: 'same' },
  { who: 'Rohith', text: 'egg maggi and a masala chai for me' },
];

/** The first script line that has not been sent yet, so a reload or reset stays in step. */
export function nextScriptLine(messages) {
  const sent = new Set(messages.map((m) => `${m.senderName}|${m.messageText}`));
  const index = LINES.findIndex((line) => !sent.has(`${line.who}|${line.text}`));
  return index < 0 ? null : { ...LINES[index], number: index + 1, total: LINES.length };
}
