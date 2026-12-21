// Offers Daygrid as a desktop app. Only the Claude desktop app can install it, so elsewhere there is no button.
let desktop = null;
let state = '';
let tell = () => {};
export const installState = () => state;

const settle = (next) => {
  state = next === 'available' || (next === 'installed' && desktop.install.open) ? next : '';
  tell();
};

export async function startInstall(onState) {
  tell = onState;
  try {
    desktop = await globalThis.claude?.use?.('desktop');
    // In its own window it is already installed. It only needs its icon there.
    if (desktop?.app) await setIcon();
    else if (desktop?.install) settle(await desktop.install.state());
  } catch (error) {
    console.info('Installing is not available', error);
  }
}

async function setIcon() {
  const image = new Image();
  image.src = 'icons/icon-192.png';
  await image.decode();
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 256;
  canvas.getContext('2d').drawImage(image, 0, 0, 256, 256);
  await desktop.app.dock.setIcon(canvas.toDataURL('image/png'));
}

export async function installApp(say) {
  try {
    const answer = await (state === 'installed' ? desktop.install.open() : desktop.install.request());
    if (answer === 'installed') {
      say('Daygrid is being installed. You find it in the Start menu.');
      settle(answer);
    } else if (answer === 'failed' || answer === 'unavailable') say('That did not work. Use the menu of this page in the Claude app and choose Install as app.');
  } catch (error) {
    console.warn('Install', error);
    say('That did not work. Use the menu of this page in the Claude app and choose Install as app.');
  }
}
