// GENERATED from config/source/{test,prod}.json by server/scripts/sync-config-base.ts. Do not edit.
import type { BaseConfig, Channel } from "../_shared/config_build.ts";

export const BASE: Record<Channel, BaseConfig> = {
  "test": {
    "meta": {
      "schemaVersion": 1,
      "configVersion": 2,
      "channel": "test",
      "issuedAt": "2026-11-17T00:00:00Z",
    },
    "killSwitches": {},
    "features": {
      "screens_all": [
        "free",
      ],
      "reads_basic": [
        "free",
      ],
      "mistake_check": [
        "free",
      ],
      "insights": [
        "free",
      ],
      "quotes": [
        "free",
      ],
      "tips": [
        "free",
      ],
      "sms_reader": [
        "free",
      ],
      "cloud_allowance": [
        "free",
      ],
      "slm_logging": [
        "free",
      ],
      "voice_cloud": [
        "free",
      ],
      "workflows": [
        "free",
      ],
      "open_loop": [
        "free",
      ],
      "learn": [
        "free",
      ],
      "ads": [
        "free",
      ],
      "chat_logging": [
        "free",
      ],
      "chat_setup": [
        "free",
      ],
      "chat_settings": [
        "free",
      ],
      "ai_trace_detail": [
        "free",
      ],
    },
    "limits": {
      "mistakeCheck": {
        "categoryMinEntries": 3,
        "categorySharePercent": 70,
        "extraZeroMinEntries": 3,
        "extraZeroTolerancePercent": 20,
        "keywordOutlierMinEntries": 3,
        "outlierSpreads": 4,
        "categoryOutlierMinEntries": 5,
        "categoryOutlierTimes": 5,
      },
      "budgetWarning": {
        "thresholds": [
          80,
          100,
        ],
      },
      "quotes": {
        "bigPurchaseTimes": 3,
        "repeatCount": 3,
        "repeatDays": 7,
        "smallMaxPercentOfUsual": 150,
        "minHistoryEntries": 5,
        "noRepeatDays": 30,
        "streakMilestones": [
          7,
          14,
          30,
          60,
          100,
          200,
          365,
        ],
      },
      "insights": {
        "paceMinElapsedDays": 3,
        "paceBandPercent": 5,
        "repetitionMinCount": 2,
        "repetitionDays": 7,
        "lastMonthMinDifferenceMinor": 10000,
        "streakMinDays": 3,
        "firstMinOtherEntries": 3,
        "noSpendMinDays": 2,
      },
    },
    "content": {
      "version": 1,
      "items": [
        {
          "id": "q-franklin-leak",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Beware of little expenses; a small leak will sink a great ship.",
          "source": "Benjamin Franklin, The Way to Wealth (1758)",
        },
        {
          "id": "q-pp-essential-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Paying for what you need is not a leak. It is the plan working.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-essential-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Rent, bills, medicine: the basics come first, and that is exactly right.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "cautionary",
          },
          "body": "A limit is a promise to your future self. Notice it, then decide.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "reflective",
          },
          "body": "You are near the line. A short pause now keeps the rest of the month calm.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "A big purchase is fine when it is chosen. Was this one chosen?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "You pay once and use it for a long time. Will you still be using it?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "reflective",
          },
          "body": "Small amounts add up quietly. Writing them down is how you keep them honest.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Fifty rupees a day is about eighteen thousand a year. Small things have long shadows.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Money in is a chance to decide, not only to spend. Set a little aside first.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Pay yourself first, even if it is small. Small and regular beats large and rare.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "Another day logged. Quiet habits build loud results.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "You keep showing up. That is the whole trick, and you are doing it.",
          "source": "Penny Pulse",
        },
        {
          "id": "i-pace-over",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_over",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, a little ahead of pace.",
        },
        {
          "id": "i-pace-on",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_on",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, right on pace.",
        },
        {
          "id": "i-pace-under",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_under",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, comfortably under pace.",
        },
        {
          "id": "i-last-less",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_less",
            ],
          },
          "body": "{amount} less on {category} than at this point last month.",
        },
        {
          "id": "i-last-more",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_more",
            ],
          },
          "body": "{amount} more on {category} than at this point last month.",
        },
        {
          "id": "i-repeat",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "repetition",
            ],
          },
          "body": "{count} {category} entries in the last {days} days.",
        },
        {
          "id": "i-streak",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "streak",
            ],
          },
          "body": "{days} days logged in a row.",
        },
        {
          "id": "i-first-expense",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_expense",
            ],
          },
          "body": "First {category} entry this month.",
        },
        {
          "id": "i-first-income",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_income",
            ],
          },
          "body": "First {category} logged this month.",
        },
        {
          "id": "i-no-spend",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "no_spend",
            ],
          },
          "body": "{count} no-spend days this month so far.",
        },
      ],
    },
  },
  "prod": {
    "meta": {
      "schemaVersion": 1,
      "configVersion": 2,
      "channel": "prod",
      "issuedAt": "2026-11-17T00:00:00Z",
    },
    "killSwitches": {},
    "features": {
      "screens_all": [
        "free",
      ],
      "reads_basic": [
        "free",
      ],
      "mistake_check": [
        "free",
      ],
      "insights": [
        "free",
      ],
      "quotes": [
        "free",
      ],
    },
    "limits": {
      "mistakeCheck": {
        "categoryMinEntries": 3,
        "categorySharePercent": 70,
        "extraZeroMinEntries": 3,
        "extraZeroTolerancePercent": 20,
        "keywordOutlierMinEntries": 3,
        "outlierSpreads": 4,
        "categoryOutlierMinEntries": 5,
        "categoryOutlierTimes": 5,
      },
      "budgetWarning": {
        "thresholds": [
          80,
          100,
        ],
      },
      "quotes": {
        "bigPurchaseTimes": 3,
        "repeatCount": 3,
        "repeatDays": 7,
        "smallMaxPercentOfUsual": 150,
        "minHistoryEntries": 5,
        "noRepeatDays": 30,
        "streakMilestones": [
          7,
          14,
          30,
          60,
          100,
          200,
          365,
        ],
      },
      "insights": {
        "paceMinElapsedDays": 3,
        "paceBandPercent": 5,
        "repetitionMinCount": 2,
        "repetitionDays": 7,
        "lastMonthMinDifferenceMinor": 10000,
        "streakMinDays": 3,
        "firstMinOtherEntries": 3,
        "noSpendMinDays": 2,
      },
    },
    "content": {
      "version": 1,
      "items": [
        {
          "id": "q-franklin-leak",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Beware of little expenses; a small leak will sink a great ship.",
          "source": "Benjamin Franklin, The Way to Wealth (1758)",
        },
        {
          "id": "q-pp-essential-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Paying for what you need is not a leak. It is the plan working.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-essential-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "essential",
            ],
            "tone": "encouraging",
          },
          "body": "Rent, bills, medicine: the basics come first, and that is exactly right.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "cautionary",
          },
          "body": "A limit is a promise to your future self. Notice it, then decide.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-budget-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "budget_crossed",
            ],
            "tone": "reflective",
          },
          "body": "You are near the line. A short pause now keeps the rest of the month calm.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "A big purchase is fine when it is chosen. Was this one chosen?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-big-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "big_purchase",
            ],
            "tone": "reflective",
          },
          "body": "You pay once and use it for a long time. Will you still be using it?",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "reflective",
          },
          "body": "Small amounts add up quietly. Writing them down is how you keep them honest.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-leak-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "small_leaks",
            ],
            "tone": "cautionary",
          },
          "body": "Fifty rupees a day is about eighteen thousand a year. Small things have long shadows.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Money in is a chance to decide, not only to spend. Set a little aside first.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-income-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "income",
            ],
            "tone": "encouraging",
          },
          "body": "Pay yourself first, even if it is small. Small and regular beats large and rare.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-1",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "Another day logged. Quiet habits build loud results.",
          "source": "Penny Pulse",
        },
        {
          "id": "q-pp-milestone-2",
          "type": "quote",
          "lang": "en",
          "tags": {
            "situation": [
              "milestone",
            ],
            "tone": "celebratory",
          },
          "body": "You keep showing up. That is the whole trick, and you are doing it.",
          "source": "Penny Pulse",
        },
        {
          "id": "i-pace-over",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_over",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, a little ahead of pace.",
        },
        {
          "id": "i-pace-on",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_on",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, right on pace.",
        },
        {
          "id": "i-pace-under",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "pace_under",
            ],
          },
          "body": "{category} is at {percent}% of its limit with {elapsed}% of the month gone, comfortably under pace.",
        },
        {
          "id": "i-last-less",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_less",
            ],
          },
          "body": "{amount} less on {category} than at this point last month.",
        },
        {
          "id": "i-last-more",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "vs_last_month_more",
            ],
          },
          "body": "{amount} more on {category} than at this point last month.",
        },
        {
          "id": "i-repeat",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "repetition",
            ],
          },
          "body": "{count} {category} entries in the last {days} days.",
        },
        {
          "id": "i-streak",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "streak",
            ],
          },
          "body": "{days} days logged in a row.",
        },
        {
          "id": "i-first-expense",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_expense",
            ],
          },
          "body": "First {category} entry this month.",
        },
        {
          "id": "i-first-income",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "first_income",
            ],
          },
          "body": "First {category} logged this month.",
        },
        {
          "id": "i-no-spend",
          "type": "insight_text",
          "lang": "en",
          "tags": {
            "situation": [
              "no_spend",
            ],
          },
          "body": "{count} no-spend days this month so far.",
        },
      ],
    },
  },
};
