export const profiles = {
  smoke: { vus: 1, duration: '15s' },
  load: {
    stages: [
      { duration: '15s', target: 10 },
      { duration: '45s', target: 10 },
      { duration: '15s', target: 0 },
    ],
  },
  stress: {
    stages: [
      { duration: '30s', target: 15 },
      { duration: '30s', target: 30 },
      { duration: '45s', target: 60 },
      { duration: '30s', target: 0 },
    ],
  },
  spike: {
    stages: [
      { duration: '10s', target: 5 },
      { duration: '2s', target: 60 },
      { duration: '20s', target: 60 },
      { duration: '20s', target: 5 },
      { duration: '10s', target: 0 },
    ],
  },
};
