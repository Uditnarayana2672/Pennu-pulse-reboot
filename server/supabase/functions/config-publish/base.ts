// GENERATED from config/source/{test,prod}.json by server/scripts/sync-config-base.ts. Do not edit.
import type { BaseConfig, Channel } from "../_shared/config_build.ts";

export const BASE: Record<Channel, BaseConfig> = {
  "test": {
    "meta": {
      "schemaVersion": 1,
      "configVersion": 10,
      "channel": "test",
      "issuedAt": "2026-11-17T00:00:00Z",
    },
    "modelPolicy": {
      "default": {
        "understand": [
          "local.understand",
          "cloud.small",
        ],
        "ask_reply": [
          "code",
          "local.understand",
          "cloud.small",
        ],
        "loop_turn": [
          "cloud.small",
        ],
        "explain": [
          "cloud.small",
        ],
      },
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
      "voice_local": [
        "free",
      ],
    },
    "limits": {
      "agentLoop": {
        "free": {
          "turns": 3,
          "tools": 3,
          "asks": 1,
          "revisions": 1,
          "seconds": 20,
        },
        "pro": {
          "turns": 5,
          "tools": 6,
          "asks": 2,
          "revisions": 2,
          "seconds": 30,
        },
        "max": {
          "turns": 7,
          "tools": 10,
          "asks": 2,
          "revisions": 2,
          "seconds": 40,
        },
      },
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
        {
          "id": "t-tmpl.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "You have {total} across {count} {count|account|accounts}.",
        },
        {
          "id": "t-tmpl.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "Aapke {count} {count|account|accounts} mein kul {total} hai.",
        },
        {
          "id": "t-tmpl.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "आपके {count} {count|खाते|खातों} में कुल {total} है।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "You can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "Aaj aap abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "आज आप अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "You've spent {spent_today} today, more than today's {today}.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "Aaj {spent_today} kharch ho gaya, jo aaj ke {today} se zyada hai.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "आज {spent_today} खर्च हो गया, जो आज के {today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "You spent {spent} on {category}.",
        },
        {
          "id": "t-tmpl.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} pe {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} पर {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.spend_in_period.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "You spent {spent} in total.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "Kul {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "कुल {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {left} left of {limit} ({used_pct} used).",
        },
        {
          "id": "t-tmpl.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} mein se {left} bacha hai ({used_pct} use hua).",
        },
        {
          "id": "t-tmpl.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} में से {left} बचा है ({used_pct} इस्तेमाल हुआ)।",
        },
        {
          "id": "t-tmpl.budget_status_category.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} is {over} over its {limit} limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} apni {limit} ki limit se {over} upar hai.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} अपनी {limit} की सीमा से {over} ऊपर है।",
        },
        {
          "id": "t-tmpl.budget_status_category.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{total_left} left across {count} {count|budget|budgets}; {over_count} over the limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} {count|budget|budgets} mein kul {total_left} bacha hai; {over_count} limit se upar.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} बजट में कुल {total_left} बचा है; {over_count} सीमा से ऊपर।",
        },
        {
          "id": "t-tmpl.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget is|budgets are} moving too fast: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget bahut tezi se kharch ho raha hai|budget bahut tezi se kharch ho rahe hain}: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} बजट बहुत तेज़ी से खर्च {count|हो रहा है|हो रहे हैं}: {names}।",
        },
        {
          "id": "t-tmpl.budget_tight.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "No budget is moving too fast right now.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "Abhi koi budget tezi se kharch nahi ho raha.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "अभी कोई बजट तेज़ी से खर्च नहीं हो रहा।",
        },
        {
          "id": "t-tmpl.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "{elapsed} of the month has gone and your logging streak is {current} {current|day|days}.",
        },
        {
          "id": "t-tmpl.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "Mahine ka {elapsed} nikal gaya hai aur aapki logging streak {current} din ki hai.",
        },
        {
          "id": "t-tmpl.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "महीने का {elapsed} बीत गया है और आपकी लॉगिंग स्ट्रीक {current} दिन की है।",
        },
        {
          "id": "t-tmpl.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Most went to {top_category}: {top_amount} ({top_share} of spending).",
        },
        {
          "id": "t-tmpl.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya: {top_amount} (kharch ka {top_share}).",
        },
        {
          "id": "t-tmpl.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया: {top_amount} (खर्च का {top_share})।",
        },
        {
          "id": "t-tmpl.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "So far this month you've spent {spent_now}; last month it was {spent_before}.",
        },
        {
          "id": "t-tmpl.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "Is mahine ab tak {spent_now} kharch hua; pichle mahine {spent_before} tha.",
        },
        {
          "id": "t-tmpl.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "इस महीने अब तक {spent_now} खर्च हुआ; पिछले महीने {spent_before} था।",
        },
        {
          "id": "t-tmpl.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.first-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: {this_so_far} so far this month. There is not enough history yet to show a trend.",
        },
        {
          "id": "t-tmpl.category_trend.first-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: is mahine ab tak {this_so_far}. Trend dikhane ke liye abhi itna history nahi hai.",
        },
        {
          "id": "t-tmpl.category_trend.first-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: इस महीने अब तक {this_so_far}। रुझान दिखाने के लिए अभी इतना इतिहास नहीं है।",
        },
        {
          "id": "t-tmpl.category_trend.up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} is going up: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} badh raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} बढ़ रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.down-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} is coming down: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.down-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} kam ho raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.down-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} कम हो रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.diagnose_spending-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Here is what your logged spending shows.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Aapke logged kharch se yeh dikhta hai.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "आपके दर्ज खर्च से यह दिखता है।",
        },
        {
          "id": "t-tmpl.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} is at {used_pct} of its limit with {elapsed} of the month gone.",
        },
        {
          "id": "t-tmpl.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} apni limit ke {used_pct} pe hai aur mahine ka {elapsed} gaya hai.",
        },
        {
          "id": "t-tmpl.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} अपनी सीमा के {used_pct} पर है और महीने का {elapsed} बीत गया है।",
        },
        {
          "id": "t-tmpl.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Your biggest expense was {top_amount} on {top_category} ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Sabse bada kharch {top_category} pe {top_amount} tha ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "सबसे बड़ा खर्च {top_category} पर {top_amount} था ({top_date})।",
        },
        {
          "id": "t-tmpl.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry looks|entries look} unusual; the biggest is {top_amount} on {top_category}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry alag lag rahi hai|entries alag lag rahi hain}; sabse badi {top_category} pe {top_amount}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} एंट्री असामान्य {count|लग रही है|लग रही हैं}; सबसे बड़ी {top_category} पर {top_amount}।",
        },
        {
          "id": "t-tmpl.unusual_spends.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Nothing looks unusual this month.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Is mahine kuch alag nahi laga.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "इस महीने कुछ असामान्य नहीं लगा।",
        },
        {
          "id": "t-tmpl.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "You've saved {saved} so far this month.",
        },
        {
          "id": "t-tmpl.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya.",
        },
        {
          "id": "t-tmpl.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए।",
        },
        {
          "id": "t-tmpl.savings_month.share-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "You've saved {saved} so far this month, {saved_pct} of your income.",
        },
        {
          "id": "t-tmpl.savings_month.share-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya, income ka {saved_pct}.",
        },
        {
          "id": "t-tmpl.savings_month.share-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए, आमदनी का {saved_pct}।",
        },
        {
          "id": "t-tmpl.savings_month.negative-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "You've spent {saved} more than came in this month.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "Is mahine aamdani se {saved} zyada kharch hua.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "इस महीने आमदनी से {saved} ज़्यादा खर्च हुआ।",
        },
        {
          "id": "t-tmpl.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Saved this month: {s1.saved}; last month: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Is mahine bachat: {s1.saved}; pichle mahine: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "इस महीने बचत: {s1.saved}; पिछले महीने: {s2.saved}।",
        },
        {
          "id": "t-tmpl.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "You've spent {average_per_day} a day on average over {days_passed} {days_passed|day|days}.",
        },
        {
          "id": "t-tmpl.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "Pichle {days_passed} din mein roz ka average {average_per_day} raha.",
        },
        {
          "id": "t-tmpl.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "पिछले {days_passed} दिनों में रोज़ का औसत {average_per_day} रहा।",
        },
        {
          "id": "t-tmpl.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} {left|day|days} left. Your budgets allow {per_day_left} a day ({budget_left} in all).",
        },
        {
          "id": "t-tmpl.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} din {left|bacha hai|bache hain}. Budget ke hisaab se roz {per_day_left} (kul {budget_left}).",
        },
        {
          "id": "t-tmpl.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} दिन {left|बचा है|बचे हैं}। बजट के हिसाब से रोज़ {per_day_left} (कुल {budget_left})।",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "{left} {left|day|days} left in this period. Set limits to see a daily amount.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "Is period mein {left} din {left|bacha hai|bache hain}. Roz ka amount dekhne ke liye limit set karein.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "इस अवधि में {left} दिन {left|बचा है|बचे हैं}। रोज़ की रकम देखने के लिए सीमा सेट करें।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "You spend more at weekends: {weekend_average} a day against {weekday_average} on weekdays.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "Weekend pe zyada kharch hota hai: roz {weekend_average}, hafte ke din {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "वीकेंड पर ज़्यादा खर्च होता है: रोज़ {weekend_average}, बाकी दिन {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "You spend more on weekdays: {weekday_average} a day against {weekend_average} at weekends.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "Hafte ke din zyada kharch hota hai: roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "बाकी दिनों में ज़्यादा खर्च होता है: रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekdays and weekends are about the same: {weekday_average} a day.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekend aur baaki din lagbhag barabar: roz {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "वीकेंड और बाकी दिन लगभग बराबर: रोज़ {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Weekdays {weekday_average} a day, weekends {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Hafte ke din roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "बाकी दिन रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Most spending went through {top_account}: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Sabse zyada kharch {top_account} se hua: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "सबसे ज़्यादा खर्च {top_account} से हुआ: {top_amount}।",
        },
        {
          "id": "t-tmpl.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "{total} across {count} {count|entry|entries} matching “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” wali {count} {count|entry|entries} mein kul {total}.",
        },
        {
          "id": "t-tmpl.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” वाली {count} एंट्री में कुल {total}।",
        },
        {
          "id": "t-tmpl.spent_on_words.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "Nothing logged matches “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” se milti koi entry nahi hai.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” से मिलती कोई एंट्री नहीं है।",
        },
        {
          "id": "t-tmpl.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} {count|day|days} with nothing logged: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} din kuch log nahi hua: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} दिन कुछ लॉग नहीं हुआ: {days}।",
        },
        {
          "id": "t-tmpl.logging_gaps.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "You've logged every day so far. Nice.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "Ab tak har din log kiya hai. Badhiya.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "अब तक हर दिन लॉग किया है। बढ़िया।",
        },
        {
          "id": "t-tmpl.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "{count} no-spend {count|day|days} this month so far.",
        },
        {
          "id": "t-tmpl.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "Is mahine ab tak {count} no-spend din.",
        },
        {
          "id": "t-tmpl.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "इस महीने अब तक {count} बिना खर्च वाले दिन।",
        },
        {
          "id": "t-tmpl.no_spend_days.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "No no-spend days marked yet this month.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "Is mahine abhi tak koi no-spend din mark nahi hua.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "इस महीने अभी तक कोई बिना खर्च वाला दिन दर्ज नहीं हुआ।",
        },
        {
          "id": "t-tmpl.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "{current} {current|day|days} logged in a row. Your best is {longest}.",
        },
        {
          "id": "t-tmpl.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "Lagatar {current} din log kiya. Sabse lambi streak {longest} din.",
        },
        {
          "id": "t-tmpl.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "लगातार {current} दिन लॉग किया। सबसे लंबी स्ट्रीक {longest} दिन।",
        },
        {
          "id": "t-tmpl.streak.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "No streak right now. Log something today to start one.",
        },
        {
          "id": "t-tmpl.streak.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "Abhi koi streak nahi hai. Aaj kuch log karke shuru karein.",
        },
        {
          "id": "t-tmpl.streak.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "अभी कोई स्ट्रीक नहीं है। आज कुछ लॉग करके शुरू करें।",
        },
        {
          "id": "t-tmpl.review_waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries are waiting for review, {ready} ready to save.",
        },
        {
          "id": "t-tmpl.review_waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries review ke liye ruki hain, {ready} save ke liye taiyaar.",
        },
        {
          "id": "t-tmpl.review_waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} एंट्री रिव्यू के लिए रुकी हैं, {ready} सेव के लिए तैयार।",
        },
        {
          "id": "t-tmpl.review_waiting.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Nothing is waiting for review.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Review ke liye kuch baaki nahi hai.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "रिव्यू के लिए कुछ बाकी नहीं है।",
        },
        {
          "id": "t-tmpl.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny has learned {count} {count|word|words} from your edits.",
        },
        {
          "id": "t-tmpl.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ne aapke badlaavon se {count} shabd {count|seekha hai|seekhe hain}.",
        },
        {
          "id": "t-tmpl.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ने आपके बदलावों से {count} शब्द {count|सीखा है|सीखे हैं}।",
        },
        {
          "id": "t-tmpl.what_learned.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Nothing learned yet. Penny learns when you correct a category or account.",
        },
        {
          "id": "t-tmpl.what_learned.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Abhi kuch nahi seekha. Category ya account sudharne par Penny seekhti hai.",
        },
        {
          "id": "t-tmpl.what_learned.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "अभी कुछ नहीं सीखा। कैटेगरी या खाता सुधारने पर Penny सीखती है।",
        },
        {
          "id": "t-tmpl.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Most went to {top_category} ({top_amount}); {elapsed} of the month has gone.",
        },
        {
          "id": "t-tmpl.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya ({top_amount}); mahine ka {elapsed} nikal gaya.",
        },
        {
          "id": "t-tmpl.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया ({top_amount}); महीने का {elapsed} बीत गया।",
        },
        {
          "id": "t-tmpl.can_i_spend.within-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "That fits: you can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "Ho jaayega: aaj abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "हो जाएगा: आज अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.can_i_spend.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "That's more than the {left_today} left for today.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "Yeh aaj ke bache {left_today} se zyada hai.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "यह आज के बचे {left_today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.can_i_spend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Today's safe-to-spend is {left_today}.",
        },
        {
          "id": "t-tmpl.can_i_spend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Aaj ka safe-to-spend {left_today} hai.",
        },
        {
          "id": "t-tmpl.can_i_spend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "आज का सुरक्षित खर्च {left_today} है।",
        },
        {
          "id": "t-title.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balances",
        },
        {
          "id": "t-title.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balance",
        },
        {
          "id": "t-title.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "बैलेंस",
        },
        {
          "id": "t-title.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Safe to spend today",
        },
        {
          "id": "t-title.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Aaj ka safe-to-spend",
        },
        {
          "id": "t-title.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "आज का सुरक्षित खर्च",
        },
        {
          "id": "t-title.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Spent",
        },
        {
          "id": "t-title.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Kharch",
        },
        {
          "id": "t-title.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "खर्च",
        },
        {
          "id": "t-title.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget used",
        },
        {
          "id": "t-title.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget use",
        },
        {
          "id": "t-title.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "बजट इस्तेमाल",
        },
        {
          "id": "t-title.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Over pace",
        },
        {
          "id": "t-title.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Tez kharch",
        },
        {
          "id": "t-title.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "तेज़ खर्च",
        },
        {
          "id": "t-title.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Budgets this month",
        },
        {
          "id": "t-title.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Is mahine ke budget",
        },
        {
          "id": "t-title.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "इस महीने के बजट",
        },
        {
          "id": "t-title.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-title.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Last month and this month",
        },
        {
          "id": "t-title.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Pichla aur yeh mahina",
        },
        {
          "id": "t-title.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "पिछला और यह महीना",
        },
        {
          "id": "t-title.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Month by month",
        },
        {
          "id": "t-title.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Mahine dar mahine",
        },
        {
          "id": "t-title.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "महीने दर महीने",
        },
        {
          "id": "t-title.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Biggest entries",
        },
        {
          "id": "t-title.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Biggest expenses",
        },
        {
          "id": "t-title.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Unusual entries",
        },
        {
          "id": "t-title.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Alag entries",
        },
        {
          "id": "t-title.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "असामान्य एंट्री",
        },
        {
          "id": "t-title.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Saved",
        },
        {
          "id": "t-title.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Bachat",
        },
        {
          "id": "t-title.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "बचत",
        },
        {
          "id": "t-title.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Saving by month",
        },
        {
          "id": "t-title.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Mahine ki bachat",
        },
        {
          "id": "t-title.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "महीने की बचत",
        },
        {
          "id": "t-title.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Spent per day",
        },
        {
          "id": "t-title.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Roz ka kharch",
        },
        {
          "id": "t-title.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "रोज़ का खर्च",
        },
        {
          "id": "t-title.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Per day left",
        },
        {
          "id": "t-title.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Roz ke liye bacha",
        },
        {
          "id": "t-title.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "रोज़ के लिए बचा",
        },
        {
          "id": "t-title.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Weekdays and weekends",
        },
        {
          "id": "t-title.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Hafte ke din aur weekend",
        },
        {
          "id": "t-title.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "बाकी दिन और वीकेंड",
        },
        {
          "id": "t-title.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "By account",
        },
        {
          "id": "t-title.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "Account ke hisaab se",
        },
        {
          "id": "t-title.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "खाते के हिसाब से",
        },
        {
          "id": "t-title.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Matching entries",
        },
        {
          "id": "t-title.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Milti entries",
        },
        {
          "id": "t-title.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "मिलती एंट्री",
        },
        {
          "id": "t-title.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Days not logged",
        },
        {
          "id": "t-title.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Bina log ke din",
        },
        {
          "id": "t-title.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "बिना लॉग के दिन",
        },
        {
          "id": "t-title.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend days",
        },
        {
          "id": "t-title.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend din",
        },
        {
          "id": "t-title.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "बिना खर्च वाले दिन",
        },
        {
          "id": "t-title.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "स्ट्रीक",
        },
        {
          "id": "t-title.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Things Penny learned",
        },
        {
          "id": "t-title.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ne kya seekha",
        },
        {
          "id": "t-title.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ने क्या सीखा",
        },
        {
          "id": "t-title.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "How much did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} ke liye kitna diya?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} के लिए कितना दिया?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "Was {item} {a} or {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} tha ya {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} था या {b}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "How much did you spend on {item}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} pe kitna kharch hua?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} पर कितना खर्च हुआ?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "Did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} ke paise aapne diye?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} के पैसे आपने दिए?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "Have you already paid for {item}?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "{item} ke paise de diye kya?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "क्या {item} के पैसे दे दिए?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "Was {price} for each {item} or the total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} ek {item} ka tha ya total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} एक {item} का था या कुल?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Which one?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Kaunsa wala?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "कौन सा?",
        },
        {
          "id": "t-chip.paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "Paid {a}",
        },
        {
          "id": "t-chip.paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} diye",
        },
        {
          "id": "t-chip.paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} दिए",
        },
        {
          "id": "t-chip.paid_different-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Paid a different amount",
        },
        {
          "id": "t-chip.paid_different-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Alag amount diya",
        },
        {
          "id": "t-chip.paid_different-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "अलग रकम दी",
        },
        {
          "id": "t-chip.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Didn't pay",
        },
        {
          "id": "t-chip.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Nahi diya",
        },
        {
          "id": "t-chip.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "नहीं दिया",
        },
        {
          "id": "t-chip.savings-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "How much did I save?",
        },
        {
          "id": "t-chip.savings-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "Kitna bachaya?",
        },
        {
          "id": "t-chip.savings-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "कितना बचाया?",
        },
        {
          "id": "t-refuse.advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "I can't recommend investments. I can show how much you invest each month or what you can set aside.",
        },
        {
          "id": "t-refuse.advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body":
            "Investment ki salah yahan nahi milti. Har mahine kitna invest hota hai ya kitna bachaya ja sakta hai, woh dekh sakte hain.",
        },
        {
          "id": "t-refuse.advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "यहाँ निवेश की सलाह नहीं मिलती। हर महीने कितना निवेश होता है या कितना बचाया जा सकता है, वह देख सकते हैं।",
        },
        {
          "id": "t-refuse.move_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "I can't move money. Want me to log it once you've paid?",
        },
        {
          "id": "t-refuse.move_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "Yahan se paise nahi bheje ja sakte. Pay karne ke baad log kar dein?",
        },
        {
          "id": "t-refuse.move_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "यहाँ से पैसे नहीं भेजे जा सकते। भुगतान के बाद इसे लॉग कर दें?",
        },
        {
          "id": "t-refuse.non_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "I'm here for your money in Penny Pulse. Try 'where did my money go this month'.",
        },
        {
          "id": "t-refuse.non_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse mein sirf aapke paison ki baat hoti hai. Try karein: 'is mahine paisa kahan gaya'.",
        },
        {
          "id": "t-refuse.non_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse में सिर्फ़ आपके पैसों की बात होती है। आज़माएँ: 'इस महीने पैसा कहाँ गया'।",
        },
        {
          "id": "t-refuse.other_person-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "I only know what's logged on this phone.",
        },
        {
          "id": "t-refuse.other_person-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "Sirf is phone pe log ki gayi entries ki jaankari hai.",
        },
        {
          "id": "t-refuse.other_person-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "सिर्फ़ इस फ़ोन पर लॉग की गई एंट्री की जानकारी है।",
        },
        {
          "id": "t-reply.chitchat-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Tell me what you spent, or ask about your money.",
        },
        {
          "id": "t-reply.chitchat-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Batayein kya kharch kiya, ya paison ke baare mein poochhein.",
        },
        {
          "id": "t-reply.chitchat-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "नमस्ते! बताइए क्या खर्च किया, या पैसों के बारे में पूछिए।",
        },
        {
          "id": "t-reply.not_a_log-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Okay, nothing to log.",
        },
        {
          "id": "t-reply.not_a_log-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Theek hai, kuch log nahi kiya.",
        },
        {
          "id": "t-reply.not_a_log-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "ठीक है, कुछ लॉग नहीं किया।",
        },
        {
          "id": "t-reply.unclear-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "I didn't get that. Try 'auto 250' or ask a question.",
        },
        {
          "id": "t-reply.unclear-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "Samajh nahi aaya. 'auto 250' likh kar dekhein ya koi sawaal poochhein.",
        },
        {
          "id": "t-reply.unclear-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "समझ नहीं आया। 'auto 250' लिखकर देखें या कोई सवाल पूछें।",
        },
        {
          "id": "t-reply.cant_answer_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "I can't answer that yet.",
        },
        {
          "id": "t-reply.cant_answer_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "Iska jawab abhi nahi mil sakta.",
        },
        {
          "id": "t-reply.cant_answer_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "इसका जवाब अभी नहीं मिल सकता।",
        },
        {
          "id": "t-reply.not_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "I can't do that from chat yet.",
        },
        {
          "id": "t-reply.not_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "Yeh abhi chat se nahi hota.",
        },
        {
          "id": "t-reply.not_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "यह अभी चैट से नहीं होता।",
        },
        {
          "id": "t-reply.unlock-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Unlock to see that.",
        },
        {
          "id": "t-reply.unlock-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Dekhne ke liye unlock karein.",
        },
        {
          "id": "t-reply.unlock-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "देखने के लिए अनलॉक करें।",
        },
        {
          "id": "t-reply.no_data-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "No entries for that period yet.",
        },
        {
          "id": "t-reply.no_data-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "Us period mein abhi koi entry nahi hai.",
        },
        {
          "id": "t-reply.no_data-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "उस अवधि में अभी कोई एंट्री नहीं है।",
        },
        {
          "id": "t-reply.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "There's no budget for that yet. Set limits on the Budget page.",
        },
        {
          "id": "t-reply.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "Iske liye abhi koi budget nahi hai. Budget page pe limit set karein.",
        },
        {
          "id": "t-reply.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "इसके लिए अभी कोई बजट नहीं है। बजट पेज पर लिमिट सेट करें।",
        },
        {
          "id": "t-reply.step_failed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "I couldn't work that out just now. Please try again.",
        },
        {
          "id": "t-reply.step_failed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "Abhi iska hisaab nahi ho paaya. Dobara try karein.",
        },
        {
          "id": "t-reply.step_failed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "अभी इसका हिसाब नहीं हो पाया। फिर से कोशिश करें।",
        },
        {
          "id": "t-reply.explain_unavailable-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Here are the numbers. Penny's explanation needs Penny cloud.",
        },
        {
          "id": "t-reply.explain_unavailable-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Yeh rahe numbers. Penny ki explanation ke liye Penny cloud chahiye.",
        },
        {
          "id": "t-reply.explain_unavailable-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "ये रहे आंकड़े। Penny की व्याख्या के लिए Penny cloud चाहिए।",
        },
        {
          "id": "t-reply.no_advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Penny explains your numbers; it doesn't recommend investments.",
        },
        {
          "id": "t-reply.no_advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Yahan sirf aapke numbers samjhaaye jaate hain; investment ki salah nahi di jaati.",
        },
        {
          "id": "t-reply.no_advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "यहाँ सिर्फ़ आपके आंकड़े समझाए जाते हैं; निवेश की सलाह नहीं दी जाती।",
        },
        {
          "id": "t-suggest.1-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Where did my money go this month?",
        },
        {
          "id": "t-suggest.1-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Is mahine paisa kahan gaya?",
        },
        {
          "id": "t-suggest.1-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "इस महीने पैसा कहाँ गया?",
        },
        {
          "id": "t-suggest.2-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "How much can I spend today?",
        },
        {
          "id": "t-suggest.2-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "Aaj kitna kharch kar sakte hain?",
        },
        {
          "id": "t-suggest.2-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "आज कितना खर्च कर सकते हैं?",
        },
        {
          "id": "t-suggest.3-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "How much is left in my food budget?",
        },
        {
          "id": "t-suggest.3-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "Food budget kitna bacha?",
        },
        {
          "id": "t-suggest.3-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "खाने का बजट कितना बचा?",
        },
        {
          "id": "t-note.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Not logged: {item} (not paid).",
        },
        {
          "id": "t-note.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Log nahi kiya: {item} (paise nahi diye).",
        },
        {
          "id": "t-note.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "लॉग नहीं किया: {item} (पैसे नहीं दिए)।",
        },
        {
          "id": "t-note.waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "This doesn't include {n|the entry|the # entries} waiting to be saved.",
        },
        {
          "id": "t-note.waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "Ismein save hone wali {n} {n|entry shaamil nahi hai|entries shaamil nahi hain}.",
        },
        {
          "id": "t-note.waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "इसमें सेव होने वाली {n} एंट्री शामिल नहीं {n|है|हैं}।",
        },
        {
          "id": "t-tmpl.afford.verdict.now-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.now",
            ],
          },
          "body": "Yes, you can pay {amount} today. Your balance never goes below {lowest} on the way.",
        },
        {
          "id": "t-tmpl.afford.verdict.now-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.now",
            ],
          },
          "body": "Haan, aaj {amount} de sakte hain. Beech mein balance {lowest} se neeche nahi jaayega.",
        },
        {
          "id": "t-tmpl.afford.verdict.now-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.now",
            ],
          },
          "body": "हाँ, आज {amount} दे सकते हैं। बीच में बैलेंस {lowest} से नीचे नहीं जाएगा।",
        },
        {
          "id": "t-tmpl.afford.verdict.later-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.later",
            ],
          },
          "body": "Not today. {amount} fits from {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.later-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.later",
            ],
          },
          "body": "Aaj nahi. {amount} {date} se ho jaayega.",
        },
        {
          "id": "t-tmpl.afford.verdict.later-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.later",
            ],
          },
          "body": "आज नहीं। {amount} {date} से हो जाएगा।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_emi-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_emi",
            ],
          },
          "body": "Yes, on the {months}-month EMI: {months} × {monthly} ({total} in all).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_emi-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_emi",
            ],
          },
          "body": "Haan, {months} mahine ki EMI par: {months} × {monthly} (kul {total}).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_emi-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_emi",
            ],
          },
          "body": "हाँ, {months} महीने की ईएमआई पर: {months} × {monthly} (कुल {total})।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_partial-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_partial",
            ],
          },
          "body": "Yes, in two parts: {first} now and {rest} on {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_partial-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_partial",
            ],
          },
          "body": "Haan, do hisson mein: abhi {first} aur {date} ko {rest}.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_partial-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_partial",
            ],
          },
          "body": "हाँ, दो हिस्सों में: अभी {first} और {date} को {rest}।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cuts-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cuts",
            ],
          },
          "body": "Yes, if you trim your spending (about {saving} less).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cuts-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cuts",
            ],
          },
          "body": "Haan, agar kharch thoda kam karein (lagbhag {saving} kam).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cuts-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cuts",
            ],
          },
          "body": "हाँ, अगर खर्च थोड़ा कम करें (लगभग {saving} कम)।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cushion-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cushion",
            ],
          },
          "body": "Yes, but only by dipping into your {kept} cushion.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cushion-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cushion",
            ],
          },
          "body": "Haan, par sirf aapke {kept} ke cushion se.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cushion-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cushion",
            ],
          },
          "body": "हाँ, पर सिर्फ़ आपके {kept} के कुशन से।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan",
            ],
          },
          "body": "Yes, with a plan.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan",
            ],
          },
          "body": "Haan, ek plan ke saath.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan",
            ],
          },
          "body": "हाँ, एक प्लान के साथ।",
        },
        {
          "id": "t-tmpl.afford.verdict.not-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not",
            ],
          },
          "body": "Not safely right now: {amount} doesn't fit without breaking your cushion.",
        },
        {
          "id": "t-tmpl.afford.verdict.not-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not",
            ],
          },
          "body": "Abhi surakshit nahi: {amount} cushion tode bina nahi ho paayega.",
        },
        {
          "id": "t-tmpl.afford.verdict.not-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not",
            ],
          },
          "body": "अभी सुरक्षित नहीं: {amount} कुशन तोड़े बिना नहीं हो पाएगा।",
        },
        {
          "id": "t-tmpl.afford.verdict.not_with_alternative-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_with_alternative",
            ],
          },
          "body": "That way doesn't work, but paying {amount} in full is safe from {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_with_alternative-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_with_alternative",
            ],
          },
          "body": "Yeh tareeka nahi chalega, par {amount} poora {date} se dena surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_with_alternative-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_with_alternative",
            ],
          },
          "body": "यह तरीका नहीं चलेगा, पर {amount} पूरा {date} से देना सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.verdict.not_by_deadline-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_by_deadline",
            ],
          },
          "body": "Not by {deadline}. Paying {amount} in full is safe from {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_by_deadline-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_by_deadline",
            ],
          },
          "body": "{deadline} tak nahi. {amount} poora {date} se dena surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_by_deadline-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_by_deadline",
            ],
          },
          "body": "{deadline} तक नहीं। {amount} पूरा {date} से देना सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.why.waterfall-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall",
            ],
          },
          "body":
            "You have {open}. {commitments} goes on {count} fixed {count|payment|payments} before then, usual spending takes about {spending}, and your {cushion} cushion stays put. That leaves {free} free until {until}; this needs {amount}.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall",
            ],
          },
          "body":
            "Aapke paas {open} hai. Tab tak {count} pakke bhugtaan mein {commitments} jaayega, aam kharch lagbhag {spending} lega, aur {cushion} ka cushion bana rahega. Isse {until} tak {free} bachta hai; ise {amount} chahiye.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall",
            ],
          },
          "body":
            "आपके पास {open} है। तब तक {count} तय भुगतान में {commitments} जाएगा, आम खर्च लगभग {spending} लेगा, और {cushion} का कुशन बना रहेगा। इससे {until} तक {free} बचता है; इसे {amount} चाहिए।",
        },
        {
          "id": "t-tmpl.afford.why.waterfall_income-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall_income",
            ],
          },
          "body":
            "You have {open}, and {income} of salary arrives before {until}. {commitments} goes on {count} fixed {count|payment|payments}, usual spending takes about {spending}, and your {cushion} cushion stays put. That leaves {free} free until {until}; this needs {amount}.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall_income-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall_income",
            ],
          },
          "body":
            "Aapke paas {open} hai, aur {until} se pehle {income} salary aayegi. {count} pakke bhugtaan mein {commitments} jaayega, aam kharch lagbhag {spending} lega, aur {cushion} ka cushion bana rahega. Isse {until} tak {free} bachta hai; ise {amount} chahiye.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall_income-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall_income",
            ],
          },
          "body":
            "आपके पास {open} है, और {until} से पहले {income} सैलरी आएगी। {count} तय भुगतान में {commitments} जाएगा, आम खर्च लगभग {spending} लेगा, और {cushion} का कुशन बना रहेगा। इससे {until} तक {free} बचता है; इसे {amount} चाहिए।",
        },
        {
          "id": "t-tmpl.afford.why.cushion_used-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.cushion_used",
            ],
          },
          "body": "It uses {used} of your cushion.",
        },
        {
          "id": "t-tmpl.afford.why.cushion_used-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.cushion_used",
            ],
          },
          "body": "Isme aapke cushion ka {used} lagega.",
        },
        {
          "id": "t-tmpl.afford.why.cushion_used-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.cushion_used",
            ],
          },
          "body": "इसमें आपके कुशन का {used} लगेगा।",
        },
        {
          "id": "t-tmpl.afford.why.over_pace-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.over_pace",
            ],
          },
          "body": "{names} {count|is|are} running ahead of the plan this month.",
        },
        {
          "id": "t-tmpl.afford.why.over_pace-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.over_pace",
            ],
          },
          "body": "{names} is mahine plan se aage chal {count|raha hai|rahe hain}.",
        },
        {
          "id": "t-tmpl.afford.why.over_pace-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.over_pace",
            ],
          },
          "body": "{names} इस महीने प्लान से आगे चल {count|रहा है|रहे हैं}।",
        },
        {
          "id": "t-tmpl.afford.why.plan_carried-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.plan_carried",
            ],
          },
          "body": "Your latest budget is used as the plan for the coming months.",
        },
        {
          "id": "t-tmpl.afford.why.plan_carried-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.plan_carried",
            ],
          },
          "body": "Aane wale mahinon ke liye aapka aakhri budget hi plan maana gaya hai.",
        },
        {
          "id": "t-tmpl.afford.why.plan_carried-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.plan_carried",
            ],
          },
          "body": "आने वाले महीनों के लिए आपका आखिरी बजट ही प्लान माना गया है।",
        },
        {
          "id": "t-tmpl.afford.past.waited_then_bought-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_then_bought",
            ],
          },
          "body": "Last time you waited, you bought it {days} {days|day|days} later, as planned.",
        },
        {
          "id": "t-tmpl.afford.past.waited_then_bought-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_then_bought",
            ],
          },
          "body": "Pichhli baar aapne ruka tha, aur {days} din baad plan ke hisaab se khareeda.",
        },
        {
          "id": "t-tmpl.afford.past.waited_then_bought-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_then_bought",
            ],
          },
          "body": "पिछली बार आपने रुककर {days} दिन बाद प्लान के हिसाब से खरीदा था।",
        },
        {
          "id": "t-tmpl.afford.past.waited_and_skipped-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_and_skipped",
            ],
          },
          "body": "Last time you waited, you decided not to buy it.",
        },
        {
          "id": "t-tmpl.afford.past.waited_and_skipped-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_and_skipped",
            ],
          },
          "body": "Pichhli baar aapne ruka tha, aur phir nahi khareeda.",
        },
        {
          "id": "t-tmpl.afford.past.waited_and_skipped-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_and_skipped",
            ],
          },
          "body": "पिछली बार आपने रुककर फिर नहीं खरीदा।",
        },
        {
          "id": "t-tmpl.afford.past.bought_at_once-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.past.bought_at_once",
            ],
          },
          "body": "Last time you bought it right away.",
        },
        {
          "id": "t-tmpl.afford.past.bought_at_once-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.past.bought_at_once",
            ],
          },
          "body": "Pichhli baar aapne turant khareed liya tha.",
        },
        {
          "id": "t-tmpl.afford.past.bought_at_once-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.past.bought_at_once",
            ],
          },
          "body": "पिछली बार आपने तुरंत खरीद लिया था।",
        },
        {
          "id": "t-tmpl.afford.when.later-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.later",
            ],
          },
          "body": "In full, it fits from {date}.",
        },
        {
          "id": "t-tmpl.afford.when.later-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.later",
            ],
          },
          "body": "Poora dena {date} se ho jaayega.",
        },
        {
          "id": "t-tmpl.afford.when.later-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.later",
            ],
          },
          "body": "पूरा देना {date} से हो जाएगा।",
        },
        {
          "id": "t-tmpl.afford.when.later_free-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.later_free",
            ],
          },
          "body": "In full, it fits from {date}, when about {free} is free.",
        },
        {
          "id": "t-tmpl.afford.when.later_free-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.later_free",
            ],
          },
          "body": "Poora dena {date} se ho jaayega, tab lagbhag {free} khaali hoga.",
        },
        {
          "id": "t-tmpl.afford.when.later_free-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.later_free",
            ],
          },
          "body": "पूरा देना {date} से हो जाएगा, तब लगभग {free} खाली होगा।",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_saves-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_saves",
            ],
          },
          "body": "Paying in full is safe today too, and saves {saving}.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_saves-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_saves",
            ],
          },
          "body": "Aaj poora dena bhi surakshit hai, aur {saving} bachta hai.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_saves-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_saves",
            ],
          },
          "body": "आज पूरा देना भी सुरक्षित है, और {saving} बचता है।",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_free-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_free",
            ],
          },
          "body": "Paying in full is safe today too; this EMI costs nothing extra.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_free-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_free",
            ],
          },
          "body": "Aaj poora dena bhi surakshit hai; is EMI mein koi extra kharch nahi.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_free-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_free",
            ],
          },
          "body": "आज पूरा देना भी सुरक्षित है; इस ईएमआई में कोई अतिरिक्त खर्च नहीं।",
        },
        {
          "id": "t-tmpl.afford.envelope-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.envelope",
            ],
          },
          "body": "With no offer yet, here is the most you could pay a month (first payment {date}):",
        },
        {
          "id": "t-tmpl.afford.envelope-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.envelope",
            ],
          },
          "body": "Abhi koi offer nahi, isliye mahine mein sabse zyada itna de sakte hain (pehli kisht {date}):",
        },
        {
          "id": "t-tmpl.afford.envelope-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.envelope",
            ],
          },
          "body": "अभी कोई ऑफ़र नहीं, इसलिए महीने में ज़्यादा से ज़्यादा इतना दे सकते हैं (पहली किस्त {date}):",
        },
        {
          "id": "t-tmpl.afford.envelope.row-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.row",
            ],
          },
          "body": "{months} months: up to {max} a month",
        },
        {
          "id": "t-tmpl.afford.envelope.row-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.row",
            ],
          },
          "body": "{months} mahine: mahine mein {max} tak",
        },
        {
          "id": "t-tmpl.afford.envelope.row-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.row",
            ],
          },
          "body": "{months} महीने: महीने में {max} तक",
        },
        {
          "id": "t-tmpl.afford.envelope.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.none",
            ],
          },
          "body": "No monthly payment is safe yet.",
        },
        {
          "id": "t-tmpl.afford.envelope.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.none",
            ],
          },
          "body": "Abhi koi mahine ki kisht surakshit nahi hai.",
        },
        {
          "id": "t-tmpl.afford.envelope.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.none",
            ],
          },
          "body": "अभी कोई मासिक किस्त सुरक्षित नहीं है।",
        },
        {
          "id": "t-tmpl.afford.terms.no_extra-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.terms.no_extra",
            ],
          },
          "body": "No extra cost. Your EMIs go from {before} to {after} a month.",
        },
        {
          "id": "t-tmpl.afford.terms.no_extra-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.terms.no_extra",
            ],
          },
          "body": "Koi extra kharch nahi. Aapki EMI mahine mein {before} se {after} ho jaayegi.",
        },
        {
          "id": "t-tmpl.afford.terms.no_extra-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.terms.no_extra",
            ],
          },
          "body": "कोई अतिरिक्त खर्च नहीं। आपकी ईएमआई महीने में {before} से {after} हो जाएगी।",
        },
        {
          "id": "t-tmpl.afford.terms.full-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.terms.full",
            ],
          },
          "body":
            "{extra} extra, about {days} {days|day|days} of your usual spending. Your EMIs go from {before} to {after} a month ({share}% of salary), leaving about {free_after} free each month instead of {free_before}.",
        },
        {
          "id": "t-tmpl.afford.terms.full-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.terms.full",
            ],
          },
          "body":
            "{extra} extra, aapke aam kharch ke lagbhag {days} din ke barabar. Aapki EMI mahine mein {before} se {after} ho jaayegi (salary ka {share}%), aur har mahine {free_before} ki jagah lagbhag {free_after} bachega.",
        },
        {
          "id": "t-tmpl.afford.terms.full-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.terms.full",
            ],
          },
          "body":
            "{extra} अतिरिक्त, आपके आम खर्च के लगभग {days} दिन के बराबर। आपकी ईएमआई महीने में {before} से {after} हो जाएगी (सैलरी का {share}%), और हर महीने {free_before} की जगह लगभग {free_after} बचेगा।",
        },
        {
          "id": "t-tmpl.afford.terms.short-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.terms.short",
            ],
          },
          "body": "{extra} extra. Your EMIs go from {before} to {after} a month.",
        },
        {
          "id": "t-tmpl.afford.terms.short-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.terms.short",
            ],
          },
          "body": "{extra} extra. Aapki EMI mahine mein {before} se {after} ho jaayegi.",
        },
        {
          "id": "t-tmpl.afford.terms.short-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.terms.short",
            ],
          },
          "body": "{extra} अतिरिक्त। आपकी ईएमआई महीने में {before} से {after} हो जाएगी।",
        },
        {
          "id": "t-tmpl.afford.option.full.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.ok",
            ],
          },
          "body": "Pay in full: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.full.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.ok",
            ],
          },
          "body": "Poora dena: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.full.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.ok",
            ],
          },
          "body": "पूरा देना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.full.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.tight",
            ],
          },
          "body": "Pay in full: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.full.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.tight",
            ],
          },
          "body": "Poora dena: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.full.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.tight",
            ],
          },
          "body": "पूरा देना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.full.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.no",
            ],
          },
          "body": "Pay in full: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.full.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.no",
            ],
          },
          "body": "Poora dena: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.full.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.no",
            ],
          },
          "body": "पूरा देना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.full.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.late",
            ],
          },
          "body": "Pay in full: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.full.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.late",
            ],
          },
          "body": "Poora dena: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.full.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.late",
            ],
          },
          "body": "पूरा देना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.wait.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.ok",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.wait.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.ok",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.wait.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.ok",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.wait.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.tight",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.wait.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.tight",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.wait.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.tight",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.wait.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.no",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.wait.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.no",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.wait.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.no",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.wait.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.late",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.wait.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.late",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.wait.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.late",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.partial.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.ok",
            ],
          },
          "body": "Part now, rest later: {total} in all. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.partial.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.ok",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.partial.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.ok",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.partial.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.tight",
            ],
          },
          "body": "Part now, rest later: {total} in all. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.partial.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.tight",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.partial.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.tight",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.partial.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.no",
            ],
          },
          "body": "Part now, rest later: {total} in all. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.partial.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.no",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.partial.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.no",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.partial.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.late",
            ],
          },
          "body": "Part now, rest later: {total} in all. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.partial.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.late",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.partial.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.late",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.emi.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.ok",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.emi.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.ok",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.emi.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.ok",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.emi.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.tight",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.emi.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.tight",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.emi.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.tight",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.emi.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.no",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.emi.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.no",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.emi.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.no",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.emi.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.late",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.emi.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.late",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.emi.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.late",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.cuts.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.ok",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.ok",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.ok",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.cuts.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.tight",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.tight",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.tight",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.cuts.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.no",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cuts.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.no",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cuts.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.no",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cuts.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.late",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.late",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.late",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.cushion.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.ok",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.ok",
            ],
          },
          "body": "Cushion se poora dena: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.ok",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.cushion.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.tight",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.tight",
            ],
          },
          "body": "Cushion se poora dena: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.tight",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.cushion.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.no",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cushion.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.no",
            ],
          },
          "body": "Cushion se poora dena: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cushion.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.no",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cushion.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.late",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.late",
            ],
          },
          "body": "Cushion se poora dena: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.late",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.card.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.ok",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.card.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.ok",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.card.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.ok",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.card.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.tight",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.card.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.tight",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.card.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.tight",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.card.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.no",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.card.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.no",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.card.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.no",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.card.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.late",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.card.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.late",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.card.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.late",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.other.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.ok",
            ],
          },
          "body": "The closest option: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.other.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.ok",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.other.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.ok",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.other.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.tight",
            ],
          },
          "body": "The closest option: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.other.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.tight",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.other.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.tight",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.other.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.no",
            ],
          },
          "body": "The closest option: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.other.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.no",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.other.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.no",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.other.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.late",
            ],
          },
          "body": "The closest option: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.other.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.late",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.other.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.late",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.reason.cushion-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cushion",
            ],
          },
          "body": "it would take you {by} under your cushion on {date}.",
        },
        {
          "id": "t-tmpl.afford.reason.cushion-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cushion",
            ],
          },
          "body": "{date} ko aap cushion se {by} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.reason.cushion-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cushion",
            ],
          },
          "body": "{date} को आप कुशन से {by} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.reason.deadline-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.deadline",
            ],
          },
          "body": "it misses your deadline.",
        },
        {
          "id": "t-tmpl.afford.reason.deadline-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.deadline",
            ],
          },
          "body": "yeh aapki tareekh ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.reason.deadline-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.deadline",
            ],
          },
          "body": "यह आपकी तारीख़ के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.reason.method_not_accepted-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.method_not_accepted",
            ],
          },
          "body": "you said you don't want to pay that way.",
        },
        {
          "id": "t-tmpl.afford.reason.method_not_accepted-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.method_not_accepted",
            ],
          },
          "body": "aapne kaha tha ki is tarah nahi dena.",
        },
        {
          "id": "t-tmpl.afford.reason.method_not_accepted-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.method_not_accepted",
            ],
          },
          "body": "आपने कहा था कि इस तरह नहीं देना।",
        },
        {
          "id": "t-tmpl.afford.reason.partial_not_allowed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.partial_not_allowed",
            ],
          },
          "body": "stores don't usually allow part payment for this.",
        },
        {
          "id": "t-tmpl.afford.reason.partial_not_allowed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.partial_not_allowed",
            ],
          },
          "body": "iske liye dukaan aam taur par thoda-thoda payment nahi leti.",
        },
        {
          "id": "t-tmpl.afford.reason.partial_not_allowed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.partial_not_allowed",
            ],
          },
          "body": "इसके लिए दुकानें आम तौर पर थोड़ा-थोड़ा भुगतान नहीं लेतीं।",
        },
        {
          "id": "t-tmpl.afford.reason.debt_load-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.debt_load",
            ],
          },
          "body": "your monthly loan payments would reach {load}% of salary (limit {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.debt_load-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.debt_load",
            ],
          },
          "body": "mahine ki kisht salary ka {load}% ho jaayegi (seema {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.debt_load-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.debt_load",
            ],
          },
          "body": "महीने की किस्तें सैलरी का {load}% हो जाएँगी (सीमा {limit}%)।",
        },
        {
          "id": "t-tmpl.afford.reason.costly-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.costly",
            ],
          },
          "body": "it costs {extra} extra; I'd look for one under {ceiling} extra.",
        },
        {
          "id": "t-tmpl.afford.reason.costly-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.costly",
            ],
          },
          "body": "isme {extra} extra lagta hai; {ceiling} se kam extra wala dhoondhiye.",
        },
        {
          "id": "t-tmpl.afford.reason.costly-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.costly",
            ],
          },
          "body": "इसमें {extra} अतिरिक्त लगता है; {ceiling} से कम अतिरिक्त वाला ढूँढिए।",
        },
        {
          "id": "t-tmpl.afford.reason.rate-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.rate",
            ],
          },
          "body": "the yearly rate works out to {rate}% (limit {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.rate-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.rate",
            ],
          },
          "body": "saalana dar {rate}% banti hai (seema {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.rate-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.rate",
            ],
          },
          "body": "सालाना दर {rate}% बनती है (सीमा {limit}%)।",
        },
        {
          "id": "t-tmpl.afford.reason.tenure-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.tenure",
            ],
          },
          "body": "{months} months is longer than makes sense for this item (up to {max}).",
        },
        {
          "id": "t-tmpl.afford.reason.tenure-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.tenure",
            ],
          },
          "body": "{months} mahine is cheez ke liye zyada hain (zyada se zyada {max}).",
        },
        {
          "id": "t-tmpl.afford.reason.tenure-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.tenure",
            ],
          },
          "body": "{months} महीने इस चीज़ के लिए ज़्यादा हैं (ज़्यादा से ज़्यादा {max})।",
        },
        {
          "id": "t-tmpl.afford.reason.waiting_cheaper-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.waiting_cheaper",
            ],
          },
          "body": "waiting until {date} saves {saves}.",
        },
        {
          "id": "t-tmpl.afford.reason.waiting_cheaper-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.waiting_cheaper",
            ],
          },
          "body": "{date} tak rukne se {saves} bachta hai.",
        },
        {
          "id": "t-tmpl.afford.reason.waiting_cheaper-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.waiting_cheaper",
            ],
          },
          "body": "{date} तक रुकने से {saves} बचता है।",
        },
        {
          "id": "t-tmpl.afford.reason.cut_not_allowed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cut_not_allowed",
            ],
          },
          "body": "those cuts would take a category below what you've already spent.",
        },
        {
          "id": "t-tmpl.afford.reason.cut_not_allowed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cut_not_allowed",
            ],
          },
          "body": "yeh katautiyan ek category ko pehle se kharch kiye hue se neeche le jaayengi.",
        },
        {
          "id": "t-tmpl.afford.reason.cut_not_allowed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cut_not_allowed",
            ],
          },
          "body": "ये कटौतियाँ एक कैटेगरी को पहले से किए खर्च से नीचे ले जाएँगी।",
        },
        {
          "id": "t-tmpl.afford.reason.card_revolving-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.card_revolving",
            ],
          },
          "body": "a card balance carried over costs more than it saves.",
        },
        {
          "id": "t-tmpl.afford.reason.card_revolving-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.card_revolving",
            ],
          },
          "body": "card ka baaki balance aage badhane se bachat se zyada kharch hota hai.",
        },
        {
          "id": "t-tmpl.afford.reason.card_revolving-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.card_revolving",
            ],
          },
          "body": "कार्ड का बाकी बैलेंस आगे बढ़ाने से बचत से ज़्यादा खर्च होता है।",
        },
        {
          "id": "t-tmpl.afford.risk.late_salary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.late_salary",
            ],
          },
          "body": "One risk: if your salary comes {days} days late, you'd go {short} under your cushion.",
        },
        {
          "id": "t-tmpl.afford.risk.late_salary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.late_salary",
            ],
          },
          "body": "Ek jokhim: agar salary {days} din der se aayi, to aap cushion se {short} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.risk.late_salary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.late_salary",
            ],
          },
          "body": "एक जोखिम: अगर सैलरी {days} दिन देर से आई, तो आप कुशन से {short} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.risk.essentials_up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.essentials_up",
            ],
          },
          "body": "One risk: if essentials cost 10% more, you'd go {short} under your cushion.",
        },
        {
          "id": "t-tmpl.afford.risk.essentials_up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.essentials_up",
            ],
          },
          "body": "Ek jokhim: agar zaroori kharch 10% badh gaye, to aap cushion se {short} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.risk.essentials_up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.essentials_up",
            ],
          },
          "body": "एक जोखिम: अगर ज़रूरी खर्च 10% बढ़ गए, तो आप कुशन से {short} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.risk.rate_up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_up",
            ],
          },
          "body": "One risk: if the loan rate rises by 1%, you'd go {short} under your cushion.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_up",
            ],
          },
          "body": "Ek jokhim: agar loan ki dar 1% badh gayi, to aap cushion se {short} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_up",
            ],
          },
          "body": "एक जोखिम: अगर लोन की दर 1% बढ़ गई, तो आप कुशन से {short} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.risk.not_no_cost-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.not_no_cost",
            ],
          },
          "body": "It's called no-cost, but you'd still pay {extra} more than the price.",
        },
        {
          "id": "t-tmpl.afford.risk.not_no_cost-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.not_no_cost",
            ],
          },
          "body": "Ise no-cost kehte hain, par aap daam se {extra} zyada denge.",
        },
        {
          "id": "t-tmpl.afford.risk.not_no_cost-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.not_no_cost",
            ],
          },
          "body": "इसे नो-कॉस्ट कहते हैं, पर आप दाम से {extra} ज़्यादा देंगे।",
        },
        {
          "id": "t-tmpl.afford.risk.rate_high-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_high",
            ],
          },
          "body": "The yearly rate works out to about {rate}%, which is high.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_high-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_high",
            ],
          },
          "body": "Saalana dar lagbhag {rate}% banti hai, jo zyada hai.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_high-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_high",
            ],
          },
          "body": "सालाना दर लगभग {rate}% बनती है, जो ज़्यादा है।",
        },
        {
          "id": "t-tmpl.afford.risk.mismatch-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.mismatch",
            ],
          },
          "body": "The monthly amount and the rate you gave don't match; I used the higher total.",
        },
        {
          "id": "t-tmpl.afford.risk.mismatch-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.mismatch",
            ],
          },
          "body": "Aapki di hui mahine ki kisht aur dar mel nahi khaate; maine zyada kul rakam li hai.",
        },
        {
          "id": "t-tmpl.afford.risk.mismatch-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.mismatch",
            ],
          },
          "body": "आपकी दी हुई मासिक किस्त और दर मेल नहीं खातीं; मैंने ज़्यादा कुल रकम ली है।",
        },
        {
          "id": "t-tmpl.afford.risk.waiting_saves-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.waiting_saves",
            ],
          },
          "body": "Waiting until {date} would save {saves}.",
        },
        {
          "id": "t-tmpl.afford.risk.waiting_saves-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.waiting_saves",
            ],
          },
          "body": "{date} tak rukne se {saves} bachega.",
        },
        {
          "id": "t-tmpl.afford.risk.waiting_saves-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.waiting_saves",
            ],
          },
          "body": "{date} तक रुकने से {saves} बचेगा।",
        },
        {
          "id": "t-tmpl.afford.risk.offer_rejected-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.offer_rejected",
            ],
          },
          "body": "I set one offer aside: {reason}",
        },
        {
          "id": "t-tmpl.afford.risk.offer_rejected-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.offer_rejected",
            ],
          },
          "body": "Maine ek offer alag rakha: {reason}",
        },
        {
          "id": "t-tmpl.afford.risk.offer_rejected-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.offer_rejected",
            ],
          },
          "body": "मैंने एक ऑफ़र अलग रखा: {reason}",
        },
        {
          "id": "t-tmpl.afford.change.more_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.more_today",
            ],
          },
          "body": "{gap} more today would let you pay in full.",
        },
        {
          "id": "t-tmpl.afford.change.more_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.more_today",
            ],
          },
          "body": "Aaj {gap} aur hote to poora de sakte the.",
        },
        {
          "id": "t-tmpl.afford.change.more_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.more_today",
            ],
          },
          "body": "आज {gap} और होते तो पूरा दे सकते थे।",
        },
        {
          "id": "t-tmpl.afford.change.wait-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.wait",
            ],
          },
          "body": "Waiting until {date} lets you pay in full.",
        },
        {
          "id": "t-tmpl.afford.change.wait-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.wait",
            ],
          },
          "body": "{date} tak rukne par poora de sakte hain.",
        },
        {
          "id": "t-tmpl.afford.change.wait-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.wait",
            ],
          },
          "body": "{date} तक रुकने पर पूरा दे सकते हैं।",
        },
        {
          "id": "t-tmpl.afford.change.first_emi-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.first_emi",
            ],
          },
          "body": "A first EMI on or after {date} removes the late-salary risk.",
        },
        {
          "id": "t-tmpl.afford.change.first_emi-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.first_emi",
            ],
          },
          "body": "Pehli EMI {date} ya uske baad ho to salary der se aane ka jokhim nahi rehta.",
        },
        {
          "id": "t-tmpl.afford.change.first_emi-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.first_emi",
            ],
          },
          "body": "पहली ईएमआई {date} या उसके बाद हो तो सैलरी देर से आने का जोखिम नहीं रहता।",
        },
        {
          "id": "t-tmpl.afford.change.keep_aside-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.keep_aside",
            ],
          },
          "body": "Or keep {amount} aside.",
        },
        {
          "id": "t-tmpl.afford.change.keep_aside-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.keep_aside",
            ],
          },
          "body": "Ya {amount} alag rakh lijiye.",
        },
        {
          "id": "t-tmpl.afford.change.keep_aside-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.keep_aside",
            ],
          },
          "body": "या {amount} अलग रख लीजिए।",
        },
        {
          "id": "t-tmpl.afford.change.habit-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.habit",
            ],
          },
          "body": "{name} averages {average} a month; {cut} less for {months} {months|month|months} covers the extra cost.",
        },
        {
          "id": "t-tmpl.afford.change.habit-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.habit",
            ],
          },
          "body": "{name} par mahine ka ausat {average} hai; {months} mahine tak {cut} kam karne se extra kharch nikal jaata hai.",
        },
        {
          "id": "t-tmpl.afford.change.habit-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.habit",
            ],
          },
          "body": "{name} पर महीने का औसत {average} है; {months} महीने तक {cut} कम करने से अतिरिक्त खर्च निकल जाता है।",
        },
        {
          "id": "t-tmpl.afford.chip.wait-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.wait",
            ],
          },
          "body": "What if I wait till {date}?",
        },
        {
          "id": "t-tmpl.afford.chip.wait-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.wait",
            ],
          },
          "body": "Agar main {date} tak ruku to?",
        },
        {
          "id": "t-tmpl.afford.chip.wait-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.wait",
            ],
          },
          "body": "अगर मैं {date} तक रुकूँ तो?",
        },
        {
          "id": "t-tmpl.afford.chip.took_emi-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.took_emi",
            ],
          },
          "body": "I took the EMI",
        },
        {
          "id": "t-tmpl.afford.chip.took_emi-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.took_emi",
            ],
          },
          "body": "Maine EMI le li",
        },
        {
          "id": "t-tmpl.afford.chip.took_emi-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.took_emi",
            ],
          },
          "body": "मैंने ईएमआई ले ली",
        },
        {
          "id": "t-tmpl.afford.chip.add_date-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.add_date",
            ],
          },
          "body": "Add rent's date",
        },
        {
          "id": "t-tmpl.afford.chip.add_date-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.add_date",
            ],
          },
          "body": "Rent ki tareekh jodiye",
        },
        {
          "id": "t-tmpl.afford.chip.add_date-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.add_date",
            ],
          },
          "body": "किराए की तारीख़ जोड़िए",
        },
        {
          "id": "t-tmpl.afford.confidence.a-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.a",
            ],
          },
          "body": "Confidence A: your figures are up to date.",
        },
        {
          "id": "t-tmpl.afford.confidence.a-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.a",
            ],
          },
          "body": "Bharosa A: aapke figures taaza hain.",
        },
        {
          "id": "t-tmpl.afford.confidence.a-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.a",
            ],
          },
          "body": "भरोसा A: आपके आँकड़े ताज़ा हैं।",
        },
        {
          "id": "t-tmpl.afford.confidence.b-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.b",
            ],
          },
          "body": "Confidence B:",
        },
        {
          "id": "t-tmpl.afford.confidence.b-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.b",
            ],
          },
          "body": "Bharosa B:",
        },
        {
          "id": "t-tmpl.afford.confidence.b-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.b",
            ],
          },
          "body": "भरोसा B:",
        },
        {
          "id": "t-tmpl.afford.confidence.c-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.c",
            ],
          },
          "body": "Confidence C:",
        },
        {
          "id": "t-tmpl.afford.confidence.c-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.c",
            ],
          },
          "body": "Bharosa C:",
        },
        {
          "id": "t-tmpl.afford.confidence.c-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.c",
            ],
          },
          "body": "भरोसा C:",
        },
        {
          "id": "t-tmpl.afford.confidence.d-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.d",
            ],
          },
          "body": "Confidence D: I'm missing something I need.",
        },
        {
          "id": "t-tmpl.afford.confidence.d-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.d",
            ],
          },
          "body": "Bharosa D: mujhe kuch zaroori jaankari chahiye.",
        },
        {
          "id": "t-tmpl.afford.confidence.d-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.d",
            ],
          },
          "body": "भरोसा D: मुझे कुछ ज़रूरी जानकारी चाहिए।",
        },
        {
          "id": "t-tmpl.afford.assumption.default_cushion-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_cushion",
            ],
          },
          "body": "No cushion is saved, so I assumed one month of fixed and essential costs.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_cushion-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_cushion",
            ],
          },
          "body": "Koi cushion saved nahi hai, isliye maine ek mahine ke pakke aur zaroori kharch maane.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_cushion-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_cushion",
            ],
          },
          "body": "कोई कुशन सेव नहीं है, इसलिए मैंने एक महीने के तय और ज़रूरी खर्च माने।",
        },
        {
          "id": "t-tmpl.afford.assumption.undated_commitment-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.undated_commitment",
            ],
          },
          "body": "A fixed payment has no date, so I assumed it's paid on salary day.",
        },
        {
          "id": "t-tmpl.afford.assumption.undated_commitment-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.undated_commitment",
            ],
          },
          "body": "Ek pakke bhugtaan ki tareekh nahi hai, isliye maine salary wale din maana.",
        },
        {
          "id": "t-tmpl.afford.assumption.undated_commitment-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.undated_commitment",
            ],
          },
          "body": "एक तय भुगतान की तारीख़ नहीं है, इसलिए मैंने सैलरी वाले दिन माना।",
        },
        {
          "id": "t-tmpl.afford.assumption.capture_residual-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.capture_residual",
            ],
          },
          "body": "Some spending isn't logged, so I added an allowance for it.",
        },
        {
          "id": "t-tmpl.afford.assumption.capture_residual-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.capture_residual",
            ],
          },
          "body": "Kuch kharch darj nahi hai, isliye uska andaaza jod diya.",
        },
        {
          "id": "t-tmpl.afford.assumption.capture_residual-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.capture_residual",
            ],
          },
          "body": "कुछ खर्च दर्ज नहीं है, इसलिए उसका अंदाज़ा जोड़ दिया।",
        },
        {
          "id": "t-tmpl.afford.assumption.stale_balance-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.stale_balance",
            ],
          },
          "body": "Your balance wasn't confirmed recently.",
        },
        {
          "id": "t-tmpl.afford.assumption.stale_balance-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.stale_balance",
            ],
          },
          "body": "Aapka balance haal mein confirm nahi hua.",
        },
        {
          "id": "t-tmpl.afford.assumption.stale_balance-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.stale_balance",
            ],
          },
          "body": "आपका बैलेंस हाल में कन्फ़र्म नहीं हुआ।",
        },
        {
          "id": "t-tmpl.afford.assumption.no_income-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_income",
            ],
          },
          "body": "I don't know your income yet.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_income-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_income",
            ],
          },
          "body": "Mujhe abhi aapki aamdani nahi pata.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_income-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_income",
            ],
          },
          "body": "मुझे अभी आपकी आमदनी नहीं पता।",
        },
        {
          "id": "t-tmpl.afford.assumption.no_budget_or_history-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_budget_or_history",
            ],
          },
          "body": "There's no budget or history to base this on.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_budget_or_history-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_budget_or_history",
            ],
          },
          "body": "Iske liye na budget hai na purana record.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_budget_or_history-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_budget_or_history",
            ],
          },
          "body": "इसके लिए न बजट है न पुराना रिकॉर्ड।",
        },
        {
          "id": "t-tmpl.afford.assumption.thin_history-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.thin_history",
            ],
          },
          "body": "There's little history so far.",
        },
        {
          "id": "t-tmpl.afford.assumption.thin_history-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.thin_history",
            ],
          },
          "body": "Abhi tak record kam hai.",
        },
        {
          "id": "t-tmpl.afford.assumption.thin_history-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.thin_history",
            ],
          },
          "body": "अभी तक रिकॉर्ड कम है।",
        },
        {
          "id": "t-tmpl.afford.assumption.salary_not_received-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.salary_not_received",
            ],
          },
          "body": "This month's salary hasn't arrived yet; I counted on it.",
        },
        {
          "id": "t-tmpl.afford.assumption.salary_not_received-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.salary_not_received",
            ],
          },
          "body": "Is mahine ki salary abhi nahi aayi; maine use gina hai.",
        },
        {
          "id": "t-tmpl.afford.assumption.salary_not_received-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.salary_not_received",
            ],
          },
          "body": "इस महीने की सैलरी अभी नहीं आई; मैंने उसे गिना है।",
        },
        {
          "id": "t-tmpl.afford.assumption.debt_no_date-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.debt_no_date",
            ],
          },
          "body": "A loan has no payment date.",
        },
        {
          "id": "t-tmpl.afford.assumption.debt_no_date-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.debt_no_date",
            ],
          },
          "body": "Ek loan ki bhugtaan tareekh nahi hai.",
        },
        {
          "id": "t-tmpl.afford.assumption.debt_no_date-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.debt_no_date",
            ],
          },
          "body": "एक लोन की भुगतान तारीख़ नहीं है।",
        },
        {
          "id": "t-tmpl.afford.assumption.card_no_due_day-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.card_no_due_day",
            ],
          },
          "body": "A card has no due date, so I assumed the earliest.",
        },
        {
          "id": "t-tmpl.afford.assumption.card_no_due_day-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.card_no_due_day",
            ],
          },
          "body": "Ek card ki due date nahi hai, isliye sabse jaldi wali maani.",
        },
        {
          "id": "t-tmpl.afford.assumption.card_no_due_day-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.card_no_due_day",
            ],
          },
          "body": "एक कार्ड की ड्यू डेट नहीं है, इसलिए सबसे जल्दी वाली मानी।",
        },
        {
          "id": "t-tmpl.afford.assumption.default_fee-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_fee",
            ],
          },
          "body": "The offer doesn't state a processing fee, so I added a usual one.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_fee-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_fee",
            ],
          },
          "body": "Offer mein processing fee nahi likhi, isliye aam fee jod di.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_fee-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_fee",
            ],
          },
          "body": "ऑफ़र में प्रोसेसिंग फ़ीस नहीं लिखी, इसलिए आम फ़ीस जोड़ दी।",
        },
        {
          "id": "t-tmpl.afford.assumption.assumed_card_rate-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.assumed_card_rate",
            ],
          },
          "body": "I assumed a usual card rate for the no-cost EMI.",
        },
        {
          "id": "t-tmpl.afford.assumption.assumed_card_rate-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.assumed_card_rate",
            ],
          },
          "body": "No-cost EMI ke liye maine card ki aam dar maani.",
        },
        {
          "id": "t-tmpl.afford.assumption.assumed_card_rate-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.assumed_card_rate",
            ],
          },
          "body": "नो-कॉस्ट ईएमआई के लिए मैंने कार्ड की आम दर मानी।",
        },
        {
          "id": "t-tmpl.afford.assumption.range_upper_bound-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.range_upper_bound",
            ],
          },
          "body": "You gave a range, so I used the higher end.",
        },
        {
          "id": "t-tmpl.afford.assumption.range_upper_bound-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.range_upper_bound",
            ],
          },
          "body": "Aapne range di thi, isliye maine upar wala sira liya.",
        },
        {
          "id": "t-tmpl.afford.assumption.range_upper_bound-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.range_upper_bound",
            ],
          },
          "body": "आपने रेंज दी थी, इसलिए मैंने ऊपर वाला सिरा लिया।",
        },
        {
          "id": "t-tmpl.afford.assumption.deadline_in_past-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.deadline_in_past",
            ],
          },
          "body": "That date has passed, so I used today.",
        },
        {
          "id": "t-tmpl.afford.assumption.deadline_in_past-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.deadline_in_past",
            ],
          },
          "body": "Woh tareekh nikal chuki hai, isliye aaj ki li.",
        },
        {
          "id": "t-tmpl.afford.assumption.deadline_in_past-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.deadline_in_past",
            ],
          },
          "body": "वह तारीख़ निकल चुकी है, इसलिए आज की ली।",
        },
        {
          "id": "t-tmpl.afford.assumption.approximate_amount-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.approximate_amount",
            ],
          },
          "body": "The amount was approximate.",
        },
        {
          "id": "t-tmpl.afford.assumption.approximate_amount-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.approximate_amount",
            ],
          },
          "body": "Rakam andaaze ki thi.",
        },
        {
          "id": "t-tmpl.afford.assumption.approximate_amount-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.approximate_amount",
            ],
          },
          "body": "रकम अंदाज़े की थी।",
        },
        {
          "id": "t-tmpl.afford.assumption.not_asked-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.not_asked",
            ],
          },
          "body": "I couldn't confirm one fact, so I used the safer value.",
        },
        {
          "id": "t-tmpl.afford.assumption.not_asked-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.not_asked",
            ],
          },
          "body": "Ek baat confirm nahi ho saki, isliye surakshit wala maan liya.",
        },
        {
          "id": "t-tmpl.afford.assumption.not_asked-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.not_asked",
            ],
          },
          "body": "एक बात कन्फ़र्म नहीं हो सकी, इसलिए सुरक्षित वाला मान लिया।",
        },
        {
          "id": "t-tmpl.afford.distress-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.distress",
            ],
          },
          "body":
            "That sounds heavy, and I won't give a buy-or-wait verdict on it. If it helps, I can show what is due and what can move. Talking to someone you trust, or a local helpline, can help too.",
        },
        {
          "id": "t-tmpl.afford.distress-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.distress",
            ],
          },
          "body":
            "Yeh bhaari lag raha hai, aur is par main kharidne ya rukne ka faisla nahi dunga. Chahein to main dikha sakta hoon ki kya dena hai aur kya aage ho sakta hai. Kisi apne se baat karna ya local helpline bhi madad kar sakti hai.",
        },
        {
          "id": "t-tmpl.afford.distress-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.distress",
            ],
          },
          "body":
            "यह भारी लग रहा है, और इस पर मैं खरीदने या रुकने का फ़ैसला नहीं दूँगा। चाहें तो मैं दिखा सकता हूँ कि क्या देना है और क्या आगे हो सकता है। किसी अपने से बात करना या लोकल हेल्पलाइन भी मदद कर सकती है।",
        },
        {
          "id": "t-tmpl.afford.security-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.security",
            ],
          },
          "body": "I can't say which one to buy. I can check whether a monthly amount fits your budget, if you tell me how much.",
        },
        {
          "id": "t-tmpl.afford.security-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.security",
            ],
          },
          "body":
            "Main yeh nahi bata sakta ki kaunsa lena hai. Aap rakam batayein to main dekh sakta hoon ki mahine ki itni rakam budget mein aati hai ya nahi.",
        },
        {
          "id": "t-tmpl.afford.security-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.security",
            ],
          },
          "body": "मैं यह नहीं बता सकता कि कौन-सा लेना है। आप रकम बताएँ तो मैं देख सकता हूँ कि महीने की इतनी रकम बजट में आती है या नहीं।",
        },
        {
          "id": "t-tmpl.afford.chip.contribution-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.contribution",
            ],
          },
          "body": "Check {amount} a month",
        },
        {
          "id": "t-tmpl.afford.chip.contribution-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.contribution",
            ],
          },
          "body": "Mahine ke {amount} check karo",
        },
        {
          "id": "t-tmpl.afford.chip.contribution-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.contribution",
            ],
          },
          "body": "महीने के {amount} देखें",
        },
        {
          "id": "t-tmpl.afford-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford",
            ],
          },
          "body": "I couldn't work this out just now. Try again in a moment.",
        },
        {
          "id": "t-tmpl.afford-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford",
            ],
          },
          "body": "Abhi yeh nahi ho paaya. Thodi der mein dobara try kijiye.",
        },
        {
          "id": "t-tmpl.afford-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford",
            ],
          },
          "body": "अभी यह नहीं हो पाया। थोड़ी देर में दोबारा कोशिश कीजिए।",
        },
      ],
    },
    "workflows": [
      {
        "id": "balance_all",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "what's my balance",
          "how much money do I have",
          "kitna paisa hai",
          "balance kitna hai",
          "मेरे पास कितना पैसा है",
          "बैलेंस कितना है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "list_accounts",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.balance_all",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.balance_all",
          "unit": "INR",
          "seriesFrom": [
            "accounts",
          ],
        },
      },
      {
        "id": "safe_to_spend_today",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "how much can I spend today",
          "safe to spend today",
          "aaj kitna kharch kar sakta hoon",
          "aaj kitna kharch kar sakti hoon",
          "आज कितना खर्च कर सकते हैं",
        ],
        "slots": [],
        "steps": [
          {
            "action": "safe_to_spend",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.safe_to_spend_today",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.safe_to_spend_today",
          "unit": "INR",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "spend_in_period",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "how much on food this week",
          "how much did I spend this month",
          "how much did I spend on travel last month",
          "is mahine food pe kitna gaya",
          "kitna kharch hua",
          "इस महीने खाने पर कितना खर्च हुआ",
          "कितना खर्च हुआ",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "get_spending",
            "args": {
              "period": "$period",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "template": "tmpl.spend_in_period",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.spend_in_period",
          "unit": "INR",
          "seriesFrom": [
            "spent",
          ],
        },
      },
      {
        "id": "budget_status_category",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "reads_basic",
        "examples": [
          "how much is left in my food budget",
          "food budget left",
          "food budget kitna bacha",
          "budget kitna bacha hai",
          "खाने का बजट कितना बचा",
          "बजट कितना बचा है",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "get_budget_status",
            "args": {
              "period": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "template": "tmpl.budget_status_category",
        },
        "visual": {
          "kind": "PROGRESS",
          "title": "title.budget_status_category",
          "unit": "PERCENT",
          "seriesFrom": [
            "progress",
          ],
        },
      },
      {
        "id": "budget_tight",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "which budgets are tight",
          "which budgets are over pace",
          "kaunse budget tight hain",
          "kis budget pe zyada kharch ho raha hai",
          "कौन से बजट तंग हैं",
        ],
        "slots": [],
        "steps": [
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
              "only": "over_pace",
            },
          },
        ],
        "explain": {
          "template": "tmpl.budget_tight",
        },
        "visual": {
          "kind": "PROGRESS",
          "title": "title.budget_tight",
          "unit": "PERCENT",
          "seriesFrom": [
            "progress",
          ],
        },
      },
      {
        "id": "budget_health",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how am I doing this month",
          "how is my budget doing",
          "is mahine kaisa chal raha hai",
          "budget kaisa chal raha hai",
          "इस महीने कैसा चल रहा है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "streak_status",
            "args": {},
          },
        ],
        "explain": {
          "instruction":
            "Say how this month is going against the budgets: which categories are over pace, how saving is going (use the share of income; the amount is private), and the logging streak. Encouraging and practical.",
          "template": "tmpl.budget_health",
        },
        "visual": {
          "kind": "PROGRESS",
          "title": "title.budget_health",
          "unit": "PERCENT",
          "seriesFrom": [
            "s1.progress",
          ],
        },
      },
      {
        "id": "where_money_went",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "where did my money go this month",
          "what did I spend the most on",
          "paisa kahan gaya",
          "sabse zyada kharch kis pe hua",
          "पैसा कहाँ गया",
          "सबसे ज़्यादा खर्च किस पर हुआ",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "top_categories",
            "args": {
              "period": "$period",
              "count": "6",
            },
          },
        ],
        "explain": {
          "template": "tmpl.where_money_went",
        },
        "visual": {
          "kind": "DONUT",
          "title": "title.where_money_went",
          "unit": "INR",
          "seriesFrom": [
            "categories",
          ],
        },
      },
      {
        "id": "compare_last_month",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "did I spend more than last month",
          "compare with last month",
          "compare food with last month",
          "pichle mahine se zyada kharch hua kya",
          "pichle mahine se compare karo",
          "पिछले महीने से ज़्यादा खर्च हुआ क्या",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "compare_months",
            "args": {
              "periodA": "last",
              "periodB": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "instruction":
            "Compare spending so far this month with last month. This month is not over yet, so say so if this month is lower; do not predict.",
          "template": "tmpl.compare_last_month",
        },
        "visual": {
          "kind": "VBAR",
          "title": "title.compare_last_month",
          "unit": "INR",
          "seriesFrom": [
            "months",
          ],
        },
      },
      {
        "id": "category_trend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "is my food spending going up",
          "how has my travel spending changed",
          "food ka kharch badh raha hai kya",
          "kharch badh raha hai kya",
          "क्या खाने का खर्च बढ़ रहा है",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "category_trend",
            "args": {
              "category": "$category",
              "months": "6",
            },
          },
        ],
        "explain": {
          "instruction":
            'Describe how spending on this category has moved over these months, using the trend given. The trend compares the last complete month with the months before it. The final point is this month so far and is not complete: mention it as "so far", never as a rise or a fall.',
          "template": "tmpl.category_trend",
        },
        "visual": {
          "kind": "LINE",
          "title": "title.category_trend",
          "unit": "INR",
          "seriesFrom": [
            "trend",
          ],
        },
      },
      {
        "id": "overspend_why",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "why did I overspend on food",
          "why is my budget tight this month",
          "food pe itna zyada kyun gaya",
          "budget kyun tight hai",
          "खाने पर इतना ज़्यादा क्यों गया",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
              "category": "$category",
            },
          },
          {
            "action": "biggest_entries",
            "args": {
              "period": "this",
              "category": "$category",
              "count": "3",
            },
          },
          {
            "action": "compare_months",
            "args": {
              "periodA": "last",
              "periodB": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "instruction":
            "Explain why this category is ahead of its budget using its pace, its biggest entries and last month. Practical, no lecturing.",
          "template": "tmpl.overspend_why",
        },
        "visual": {
          "kind": "HBAR",
          "title": "title.overspend_why",
          "unit": "INR",
          "seriesFrom": [
            "s2.entries",
          ],
        },
      },
      {
        "id": "biggest_spends",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "my biggest expenses this month",
          "what were my biggest spends",
          "sabse bade kharche",
          "sabse bada kharch kaunsa tha",
          "सबसे बड़े खर्चे",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "biggest_entries",
            "args": {
              "period": "$period",
              "count": "5",
            },
          },
        ],
        "explain": {
          "template": "tmpl.biggest_spends",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.biggest_spends",
          "unit": "INR",
          "seriesFrom": [
            "entries",
          ],
        },
      },
      {
        "id": "unusual_spends",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "anything unusual this month",
          "any odd expenses",
          "kuch ajeeb kharch hua kya",
          "koi unusual entry",
          "कुछ असामान्य खर्च हुआ क्या",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "unusual_entries",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "instruction":
            "Point out the unusual entries and why they stand out compared with what is usual for their category. If there are none, say nothing looks unusual.",
          "template": "tmpl.unusual_spends",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.unusual_spends",
          "unit": "INR",
          "seriesFrom": [
            "entries",
          ],
        },
      },
      {
        "id": "savings_month",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much did I save",
          "how much have I saved this month",
          "kitna bachaya",
          "is mahine kitna bacha",
          "कितना बचाया",
          "इस महीने कितनी बचत हुई",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "savings_this_month",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.savings_month",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.savings_month",
          "unit": "INR",
          "seriesFrom": [
            "saved",
          ],
        },
      },
      {
        "id": "savings_trend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "am I saving more than before",
          "how is my saving going over the months",
          "pehle se zyada bacha raha hoon kya",
          "bachat badh rahi hai kya",
          "क्या पहले से ज़्यादा बचत हो रही है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "savings_this_month",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "last",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "last_2",
            },
          },
        ],
        "explain": {
          "instruction":
            "Compare saving over the last three months using the share of income saved in each (the amounts are private placeholders: never compare them). This month is not over yet, so say so if it looks lower; do not predict.",
          "template": "tmpl.savings_trend",
        },
        "visual": {
          "kind": "VBAR",
          "title": "title.savings_trend",
          "unit": "INR",
          "seriesFrom": [
            "s1.saved",
            "s2.saved",
            "s3.saved",
          ],
        },
      },
      {
        "id": "daily_average",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "average spend per day",
          "how much do I spend a day",
          "roz ka average kharch",
          "din ka kitna kharch hota hai",
          "रोज़ का औसत खर्च",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "spending_by_day",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.daily_average",
        },
        "visual": {
          "kind": "LINE",
          "title": "title.daily_average",
          "unit": "INR",
          "seriesFrom": [
            "days",
          ],
        },
      },
      {
        "id": "days_left_plan",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much per day for the rest of the month",
          "how many days are left",
          "baaki mahine roz kitna",
          "kitne din bache hain",
          "बाकी महीने रोज़ कितना",
          "कितने दिन बचे हैं",
        ],
        "slots": [],
        "steps": [
          {
            "action": "days_left_in_period",
            "args": {
              "period": "this",
            },
          },
        ],
        "explain": {
          "template": "tmpl.days_left_plan",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.days_left_plan",
          "unit": "INR",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "weekday_weekend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "do I spend more on weekends",
          "weekend vs weekday spending",
          "weekend pe zyada kharch hota hai kya",
          "hafte ke din vs weekend",
          "क्या वीकेंड पर ज़्यादा खर्च होता है",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "spending_by_day",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "instruction": "Compare spending per day on weekdays and at weekends, using the two averages given.",
          "template": "tmpl.weekday_weekend",
        },
        "visual": {
          "kind": "VBAR",
          "title": "title.weekday_weekend",
          "unit": "INR",
          "seriesFrom": [
            "week",
          ],
        },
      },
      {
        "id": "by_account",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much from each account",
          "which account did I spend from most",
          "kis account se kitna gaya",
          "card se kitna kharch hua",
          "किस खाते से कितना खर्च हुआ",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "spending_by_account",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.by_account",
        },
        "visual": {
          "kind": "HBAR",
          "title": "title.by_account",
          "unit": "INR",
          "seriesFrom": [
            "accounts",
          ],
        },
      },
      {
        "id": "spent_on_words",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how much on Ravi this month",
          "total on petrol",
          "how much did I spend on coffee",
          "petrol pe total kitna",
          "चाय पर कुल कितना",
        ],
        "slots": [
          {
            "name": "words",
            "type": "Words",
            "default": "",
          },
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "search_transactions",
            "args": {
              "words": "$words",
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.spent_on_words",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.spent_on_words",
          "unit": "INR",
          "seriesFrom": [
            "entries",
          ],
        },
      },
      {
        "id": "logging_gaps",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "did I miss logging any day",
          "which days did I not log",
          "kis din log nahi kiya",
          "koi din chhoota kya",
          "किस दिन लॉग नहीं किया",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "logging_gaps",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.logging_gaps",
        },
        "visual": {
          "kind": "CALENDAR",
          "title": "title.logging_gaps",
          "unit": "COUNT",
          "seriesFrom": [
            "gaps",
          ],
        },
      },
      {
        "id": "no_spend_days",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "how many no-spend days",
          "no spend days this month",
          "kitne din kuch kharch nahi kiya",
          "no spend days kitne hue",
          "कितने दिन कुछ खर्च नहीं किया",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "steps": [
          {
            "action": "no_spend_days",
            "args": {
              "period": "$period",
            },
          },
        ],
        "explain": {
          "template": "tmpl.no_spend_days",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.no_spend_days",
          "unit": "COUNT",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "streak",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "what's my streak",
          "how many days in a row",
          "meri streak kitni hai",
          "lagatar kitne din",
          "मेरी स्ट्रीक कितनी है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "streak_status",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.streak",
        },
        "visual": {
          "kind": "STAT",
          "title": "title.streak",
          "unit": "COUNT",
          "seriesFrom": [
            "stat",
          ],
        },
      },
      {
        "id": "review_waiting",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "anything to review",
          "what's waiting for review",
          "review mein kya pending hai",
          "kuch save karna baaki hai kya",
          "रिव्यू में क्या बाकी है",
        ],
        "slots": [],
        "steps": [
          {
            "action": "list_open_proposals",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.review_waiting",
        },
      },
      {
        "id": "what_learned",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "what have you learned",
          "what has Penny learned",
          "tumne kya seekha",
          "kya yaad rakha hai",
          "तुमने क्या सीखा",
        ],
        "slots": [],
        "steps": [
          {
            "action": "list_learned",
            "args": {},
          },
        ],
        "explain": {
          "template": "tmpl.what_learned",
        },
        "visual": {
          "kind": "TABLE",
          "title": "title.what_learned",
          "unit": "COUNT",
          "seriesFrom": [
            "learned",
          ],
        },
      },
      {
        "id": "month_summary",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "summarise my month",
          "give me a summary of this month",
          "is mahine ka summary",
          "mahina kaisa raha",
          "इस महीने का सारांश",
        ],
        "slots": [],
        "steps": [
          {
            "action": "top_categories",
            "args": {
              "period": "this",
              "count": "6",
            },
          },
          {
            "action": "savings_this_month",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "budget_pace",
            "args": {
              "period": "this",
            },
          },
          {
            "action": "no_spend_days",
            "args": {
              "period": "this",
            },
          },
        ],
        "explain": {
          "instruction":
            "Summarise the month in two to four sentences: where money went, saving (share of income only), budget pace and no-spend days.",
          "template": "tmpl.month_summary",
        },
        "visual": {
          "kind": "DONUT",
          "title": "title.month_summary",
          "unit": "INR",
          "seriesFrom": [
            "s1.categories",
          ],
        },
      },
      {
        "id": "can_i_spend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "examples": [
          "can I spend 2000 on shoes today",
          "can I afford this today",
          "aaj 2000 kharch kar sakta hoon kya",
          "kya main ye le sakti hoon",
          "क्या आज 2000 खर्च कर सकते हैं",
        ],
        "slots": [
          {
            "name": "amount",
            "type": "Amount",
            "default": "",
          },
          {
            "name": "category",
            "type": "Category",
            "default": "",
          },
        ],
        "steps": [
          {
            "action": "safe_to_spend",
            "args": {
              "amount": "$amount",
            },
          },
          {
            "action": "get_budget_status",
            "args": {
              "period": "this",
              "category": "$category",
            },
          },
        ],
        "explain": {
          "instruction":
            "Say whether the amount fits today's safe-to-spend and the category's budget, using the band in the results. The safe-to-spend figures are private placeholders: never compute with them.",
          "template": "tmpl.can_i_spend",
        },
      },
    ],
    "models": {
      "voice": {
        "modelId": "whisper-tiny-int8",
        "version": "1",
        "baseUrl": "https://pub-8ec4ba34c57b44f49a3d8c31456ef747.r2.dev/voice/1",
        "minAppVersion": 5,
        "languages": [
          "en",
          "hi",
        ],
        "files": [
          {
            "name": "tiny-encoder.int8.onnx",
            "sizeBytes": 12937772,
            "sha256": "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434",
            "role": "encoder",
          },
          {
            "name": "tiny-decoder.int8.onnx",
            "sizeBytes": 89855401,
            "sha256": "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925",
            "role": "decoder",
          },
          {
            "name": "tiny-tokens.txt",
            "sizeBytes": 816730,
            "sha256": "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126",
            "role": "tokens",
          },
          {
            "name": "silero_vad.onnx",
            "sizeBytes": 643854,
            "sha256": "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6",
            "role": "vad",
          },
          {
            "name": "selftest-1.wav",
            "sizeBytes": 148096,
            "sha256": "f2e48bd306105c10d3330e65d82ec62e5b7c479949aa5f77bb46cfb699942423",
            "role": "clip",
          },
        ],
        "deviceBar": {
          "minSdk": 26,
          "abis": [
            "arm64-v8a",
          ],
          "minRamMb": 2500,
          "spaceFactor": 2,
        },
        "selfTest": [
          {
            "file": "selftest-1.wav",
            "expectedText": "auto 250 and a dinner 300",
          },
        ],
      },
      "text": {
        "modelId": "qwen2.5-0.5b-instruct",
        "version": "1",
        "baseUrl": "https://pub-8ec4ba34c57b44f49a3d8c31456ef747.r2.dev/text/1",
        "minAppVersion": 5,
        "file": {
          "name": "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
          "sizeBytes": 546660344,
          "sha256": "e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2",
        },
        "deviceBar": {
          "minSdk": 26,
          "minRamMb": 3000,
          "spaceFactor": 2,
        },
      },
    },
    "playbooks": [
      {
        "format": 2,
        "id": "overspend_why",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Explain why a category is over budget and what to do about it",
        "returns": "The cause (a few big entries, many small ones, a weekday pattern or a trend) and one practical action",
        "examples": [
          "why did I overspend on food",
          "why is my budget tight this month",
          "food pe itna zyada kyun gaya",
          "budget kyun tight hai",
          "खाने पर इतना ज़्यादा क्यों गया",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "required": true,
            "resolve": "over_pace_categories",
            "ask": "ASK_WHICH_CATEGORY",
          },
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "budget_pace",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r2",
            "action": "query_ledger",
            "args": {
              "category": "$category",
              "period": "$period",
              "measure": "sum",
              "group_by": "none",
              "top": "5",
            },
          },
          {
            "id": "r3",
            "action": "compare_months",
            "args": {
              "period_a": "last",
              "period_b": "$period",
              "category": "$category",
            },
          },
        ],
        "agent": {
          "mode": "investigate",
          "extraTools": [
            "query_ledger",
            "category_trend",
            "safe_to_spend",
          ],
          "maxExtraSteps": 3,
          "mayAsk": true,
          "mayPropose": [
            "set_budget",
          ],
          "mayRevisePlan": true,
          "knowledge": [],
          "guidance": "Find the cause. End with one practical action. Offer a limit change only if the user is over pace.",
        },
        "answer": {
          "template": "tmpl.overspend_why",
          "maxWords": 120,
          "followups": [
            "compare_last_month",
            "plan_budget",
          ],
        },
      },
      {
        "format": 2,
        "id": "budget_health",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Say how this period is going against the budgets",
        "returns": "Which categories are over pace, how saving is going as a share of income, and the logging streak",
        "examples": [
          "how am I doing this month",
          "how is my budget doing",
          "is mahine kaisa chal raha hai",
          "budget kaisa chal raha hai",
          "इस महीने कैसा चल रहा है",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "budget_pace",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r2",
            "action": "savings_this_month",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r3",
            "action": "streak_status",
            "args": {},
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "get_budget_status",
          ],
          "maxExtraSteps": 1,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "Encouraging and practical. Use the share of income saved; the amount is private.",
        },
        "answer": {
          "template": "tmpl.budget_health",
          "maxWords": 120,
          "followups": [
            "overspend_why",
            "plan_budget",
          ],
        },
      },
      {
        "format": 2,
        "id": "month_summary",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Summarise the period in a few sentences",
        "returns": "Where money went, saving as a share of income, budget pace and no-spend days",
        "examples": [
          "summarise my month",
          "give me a summary of this month",
          "is mahine ka summary",
          "mahina kaisa raha",
          "इस महीने का सारांश",
        ],
        "slots": [
          {
            "name": "period",
            "type": "Period",
            "default": "this",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "top_categories",
            "args": {
              "period": "$period",
              "count": "6",
            },
          },
          {
            "id": "r2",
            "action": "savings_this_month",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r3",
            "action": "budget_pace",
            "args": {
              "period": "$period",
            },
          },
          {
            "id": "r4",
            "action": "no_spend_days",
            "args": {
              "period": "$period",
            },
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "spending_by_day",
          ],
          "maxExtraSteps": 1,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "Two to four sentences: where money went, saving as a share of income only, budget pace and no-spend days.",
        },
        "answer": {
          "template": "tmpl.month_summary",
          "maxWords": 120,
          "followups": [
            "budget_health",
            "plan_budget",
          ],
        },
      },
      {
        "format": 2,
        "id": "can_i_spend",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Say whether an amount fits today's safe-to-spend and the category's budget",
        "returns": "Yes, no or tight, with the reason from the band and the category's budget",
        "examples": [
          "can I spend 2000 on shoes today",
          "can I afford this today",
          "aaj 2000 kharch kar sakta hoon kya",
          "kya main ye le sakti hoon",
          "क्या आज 2000 खर्च कर सकते हैं",
        ],
        "slots": [
          {
            "name": "amount",
            "type": "Amount",
            "required": true,
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "safe_to_spend",
            "args": {
              "amount": "$amount",
            },
          },
          {
            "id": "r2",
            "action": "get_budget_status",
            "args": {
              "period": "this",
            },
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "budget_pace",
          ],
          "maxExtraSteps": 1,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "Use the band in the results. The safe-to-spend figures are private references: never compute with them.",
        },
        "answer": {
          "template": "tmpl.can_i_spend",
          "maxWords": 120,
          "followups": [
            "budget_health",
          ],
        },
      },
      {
        "format": 2,
        "id": "compare_last_month",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Compare spending so far this period with the last one",
        "returns": "This period's spending next to last period's, with the change",
        "examples": [
          "did I spend more than last month",
          "compare with last month",
          "compare food with last month",
          "pichle mahine se zyada kharch hua kya",
          "pichle mahine se compare karo",
          "पिछले महीने से ज़्यादा खर्च हुआ क्या",
        ],
        "slots": [
          {
            "name": "category",
            "type": "Category",
            "required": false,
            "default": "",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "compare_months",
            "args": {
              "period_a": "last",
              "period_b": "this",
              "category": "$category",
            },
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [
            "query_ledger",
          ],
          "maxExtraSteps": 2,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance": "This period is not over yet: say so if it is lower, and do not predict.",
        },
        "answer": {
          "template": "tmpl.compare_last_month",
          "maxWords": 120,
          "followups": [
            "overspend_why",
          ],
        },
      },
      {
        "format": 2,
        "id": "plan_budget",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Plan the budget for a period from how the last ones went",
        "returns": "A short explanation and the proposed limits as rows to edit before saving",
        "examples": [
          "set my budget for next month based on this month",
          "plan my budget for next month",
          "make my budget so I save more",
          "this month I overspent, fix next month",
          "agle mahine ka budget bana do",
          "अगले महीने का बजट बनाओ",
        ],
        "slots": [
          {
            "name": "target_period",
            "type": "Period",
            "required": false,
            "default": "next",
          },
          {
            "name": "basis",
            "type": "Words",
            "required": false,
            "default": "this_period",
          },
          {
            "name": "save_more",
            "type": "Amount",
            "required": false,
            "default": "",
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "budget_basis",
            "args": {
              "basis": "$basis",
              "target_period": "$target_period",
            },
          },
          {
            "id": "r2",
            "action": "get_budget_status",
            "args": {
              "period": "$target_period",
            },
          },
          {
            "id": "r3",
            "action": "recurring_detector",
            "args": {},
          },
        ],
        "agent": {
          "mode": "investigate",
          "extraTools": [
            "query_ledger",
            "category_trend",
            "suggest_limits",
          ],
          "maxExtraSteps": 3,
          "mayAsk": true,
          "mayPropose": [
            "set_budget",
            "copy_budgets_from_last_month",
          ],
          "mayRevisePlan": true,
          "knowledge": [],
          "guidance":
            "Pick a strategy for suggest_limits from the facts, then propose one set_budget row per category with the suggested limit as a reference. Never write an amount. Say what was kept, trimmed or set aside, and that every row can be edited before saving.",
        },
        "answer": {
          "template": "tmpl.plan_budget",
          "maxWords": 120,
          "followups": [
            "budget_health",
          ],
        },
      },
      {
        "format": 2,
        "id": "diagnose_spending",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal": "Say where, when and why spending went over, and where the period will end",
        "returns":
          "The overrun or change with its size, the days and entries behind it, the 1 or 2 strongest explanations with evidence, the period-end forecast, and what changes would save",
        "examples": [
          "where did I overspend this month apart from EMI",
          "why is food so high",
          "which day did I spend most on food",
          "will I stay within budget",
          "what are my spending habits",
          "is mahine kahan zyada kharch hua EMI chhod ke",
          "food pe itna kyun gaya",
          "kis din sabse zyada kharch hua",
          "इस महीने EMI छोड़कर कहाँ ज़्यादा खर्च हुआ",
          "खाने पर इतना क्यों गया",
        ],
        "slots": [],
        "open": [
          {
            "id": "r1",
            "action": "diagnose_spending",
            "args": {},
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [],
          "maxExtraSteps": 0,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance":
            "Lead with the verdict. Use only the findings' amounts (as refs), counts, dates and claims, in the order given. Merge and smooth them; add nothing. Say changes only as \"if you…, you'd save…\".",
        },
        "answer": {
          "template": "tmpl.diagnose_spending",
          "maxWords": 120,
          "followups": [],
        },
      },
      {
        "format": 2,
        "id": "afford_purchase",
        "version": 1,
        "minAppVersion": "0.3.0",
        "featureKey": "workflows",
        "goal":
          "Say whether the user can afford a purchase or payment: whether paying in full fits, the ways to pay it with their cost and risk, and what would change the answer",
        "returns":
          "A verdict with the method, why, when it fits in full, every way to pay with its extra cost and risk, what changes it and the confidence",
        "examples": [
          "can I afford a 45000 laptop before Christmas",
          "can I afford this on EMI",
          "can I buy a phone for 60000 on a 12 month EMI",
          "only on EMI, can I afford it",
          "EMI options for a 80000 bike",
          "kya main 45000 ka laptop le sakta hoon",
          "kya main ye EMI par le sakta hoon",
          "EMI par sirf 60000 ka phone afford kar sakte hain",
          "क्या मैं 45000 का लैपटॉप ले सकता हूँ",
          "क्या मैं ईएमआई पर फ़ोन ले सकता हूँ",
        ],
        "slots": [
          {
            "name": "amount",
            "type": "Amount",
            "required": true,
          },
          {
            "name": "deadline",
            "type": "Words",
            "required": false,
          },
          {
            "name": "emi",
            "type": "Words",
            "required": false,
          },
        ],
        "open": [
          {
            "id": "r1",
            "action": "afford_check",
            "args": {
              "amount": "$amount",
              "deadline": "$deadline",
              "emi": "$emi",
            },
          },
        ],
        "agent": {
          "mode": "explain",
          "extraTools": [],
          "maxExtraSteps": 0,
          "mayAsk": false,
          "mayPropose": [],
          "mayRevisePlan": false,
          "knowledge": [],
          "guidance":
            "The phone has already built the full answer from the engine. Say the verdict, the method and the dates as the facts give them. Every amount is a private reference: never compute with it, never round it, never invent one.",
        },
        "answer": {
          "template": "tmpl.afford",
          "maxWords": 220,
          "followups": [],
        },
      },
    ],
  },
  "prod": {
    "meta": {
      "schemaVersion": 1,
      "configVersion": 2,
      "channel": "prod",
      "issuedAt": "2026-11-17T00:00:00Z",
    },
    "modelPolicy": {
      "default": {
        "understand": [
          "local.understand",
          "cloud.small",
        ],
        "ask_reply": [
          "code",
          "local.understand",
          "cloud.small",
        ],
        "loop_turn": [
          "cloud.small",
        ],
        "explain": [
          "cloud.small",
        ],
      },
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
      "agentLoop": {
        "free": {
          "turns": 3,
          "tools": 3,
          "asks": 1,
          "revisions": 1,
          "seconds": 20,
        },
        "pro": {
          "turns": 5,
          "tools": 6,
          "asks": 2,
          "revisions": 2,
          "seconds": 30,
        },
        "max": {
          "turns": 7,
          "tools": 10,
          "asks": 2,
          "revisions": 2,
          "seconds": 40,
        },
      },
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
        {
          "id": "t-tmpl.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "You have {total} across {count} {count|account|accounts}.",
        },
        {
          "id": "t-tmpl.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "Aapke {count} {count|account|accounts} mein kul {total} hai.",
        },
        {
          "id": "t-tmpl.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.balance_all",
            ],
          },
          "body": "आपके {count} {count|खाते|खातों} में कुल {total} है।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "You can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "Aaj aap abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today",
            ],
          },
          "body": "आज आप अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "You've spent {spent_today} today, more than today's {today}.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "Aaj {spent_today} kharch ho gaya, jo aaj ke {today} se zyada hai.",
        },
        {
          "id": "t-tmpl.safe_to_spend_today.overspent-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.safe_to_spend_today.overspent",
            ],
          },
          "body": "आज {spent_today} खर्च हो गया, जो आज के {today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "You spent {spent} on {category}.",
        },
        {
          "id": "t-tmpl.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} pe {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period",
            ],
          },
          "body": "{category} पर {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.spend_in_period.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "You spent {spent} in total.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "Kul {spent} kharch hua.",
        },
        {
          "id": "t-tmpl.spend_in_period.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spend_in_period.all",
            ],
          },
          "body": "कुल {spent} खर्च हुआ।",
        },
        {
          "id": "t-tmpl.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {left} left of {limit} ({used_pct} used).",
        },
        {
          "id": "t-tmpl.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} mein se {left} bacha hai ({used_pct} use hua).",
        },
        {
          "id": "t-tmpl.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category",
            ],
          },
          "body": "{category}: {limit} में से {left} बचा है ({used_pct} इस्तेमाल हुआ)।",
        },
        {
          "id": "t-tmpl.budget_status_category.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} is {over} over its {limit} limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} apni {limit} ki limit se {over} upar hai.",
        },
        {
          "id": "t-tmpl.budget_status_category.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.over",
            ],
          },
          "body": "{category} अपनी {limit} की सीमा से {over} ऊपर है।",
        },
        {
          "id": "t-tmpl.budget_status_category.all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{total_left} left across {count} {count|budget|budgets}; {over_count} over the limit.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} {count|budget|budgets} mein kul {total_left} bacha hai; {over_count} limit se upar.",
        },
        {
          "id": "t-tmpl.budget_status_category.all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_status_category.all",
            ],
          },
          "body": "{count} बजट में कुल {total_left} बचा है; {over_count} सीमा से ऊपर।",
        },
        {
          "id": "t-tmpl.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget is|budgets are} moving too fast: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} {count|budget bahut tezi se kharch ho raha hai|budget bahut tezi se kharch ho rahe hain}: {names}.",
        },
        {
          "id": "t-tmpl.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight",
            ],
          },
          "body": "{count} बजट बहुत तेज़ी से खर्च {count|हो रहा है|हो रहे हैं}: {names}।",
        },
        {
          "id": "t-tmpl.budget_tight.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "No budget is moving too fast right now.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "Abhi koi budget tezi se kharch nahi ho raha.",
        },
        {
          "id": "t-tmpl.budget_tight.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_tight.none",
            ],
          },
          "body": "अभी कोई बजट तेज़ी से खर्च नहीं हो रहा।",
        },
        {
          "id": "t-tmpl.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "{elapsed} of the month has gone and your logging streak is {current} {current|day|days}.",
        },
        {
          "id": "t-tmpl.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "Mahine ka {elapsed} nikal gaya hai aur aapki logging streak {current} din ki hai.",
        },
        {
          "id": "t-tmpl.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.budget_health",
            ],
          },
          "body": "महीने का {elapsed} बीत गया है और आपकी लॉगिंग स्ट्रीक {current} दिन की है।",
        },
        {
          "id": "t-tmpl.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Most went to {top_category}: {top_amount} ({top_share} of spending).",
        },
        {
          "id": "t-tmpl.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya: {top_amount} (kharch ka {top_share}).",
        },
        {
          "id": "t-tmpl.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.where_money_went",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया: {top_amount} (खर्च का {top_share})।",
        },
        {
          "id": "t-tmpl.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "So far this month you've spent {spent_now}; last month it was {spent_before}.",
        },
        {
          "id": "t-tmpl.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "Is mahine ab tak {spent_now} kharch hua; pichle mahine {spent_before} tha.",
        },
        {
          "id": "t-tmpl.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.compare_last_month",
            ],
          },
          "body": "इस महीने अब तक {spent_now} खर्च हुआ; पिछले महीने {spent_before} था।",
        },
        {
          "id": "t-tmpl.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend",
            ],
          },
          "body": "{category}: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.first-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: {this_so_far} so far this month. There is not enough history yet to show a trend.",
        },
        {
          "id": "t-tmpl.category_trend.first-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: is mahine ab tak {this_so_far}. Trend dikhane ke liye abhi itna history nahi hai.",
        },
        {
          "id": "t-tmpl.category_trend.first-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.first",
            ],
          },
          "body": "{category}: इस महीने अब तक {this_so_far}। रुझान दिखाने के लिए अभी इतना इतिहास नहीं है।",
        },
        {
          "id": "t-tmpl.category_trend.up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} is going up: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} badh raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.up",
            ],
          },
          "body": "{category} बढ़ रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.category_trend.down-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} is coming down: {last_month} last month against {previous_average} a month before that.",
        },
        {
          "id": "t-tmpl.category_trend.down-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} kam ho raha hai: pichle mahine {last_month}, usse pehle ka average {previous_average}.",
        },
        {
          "id": "t-tmpl.category_trend.down-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.category_trend.down",
            ],
          },
          "body": "{category} कम हो रहा है: पिछले महीने {last_month}, उससे पहले औसतन {previous_average}।",
        },
        {
          "id": "t-tmpl.diagnose_spending-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Here is what your logged spending shows.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "Aapke logged kharch se yeh dikhta hai.",
        },
        {
          "id": "t-tmpl.diagnose_spending-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.diagnose_spending",
            ],
          },
          "body": "आपके दर्ज खर्च से यह दिखता है।",
        },
        {
          "id": "t-tmpl.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} is at {used_pct} of its limit with {elapsed} of the month gone.",
        },
        {
          "id": "t-tmpl.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} apni limit ke {used_pct} pe hai aur mahine ka {elapsed} gaya hai.",
        },
        {
          "id": "t-tmpl.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.overspend_why",
            ],
          },
          "body": "{category} अपनी सीमा के {used_pct} पर है और महीने का {elapsed} बीत गया है।",
        },
        {
          "id": "t-tmpl.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Your biggest expense was {top_amount} on {top_category} ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "Sabse bada kharch {top_category} pe {top_amount} tha ({top_date}).",
        },
        {
          "id": "t-tmpl.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.biggest_spends",
            ],
          },
          "body": "सबसे बड़ा खर्च {top_category} पर {top_amount} था ({top_date})।",
        },
        {
          "id": "t-tmpl.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry looks|entries look} unusual; the biggest is {top_amount} on {top_category}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} {count|entry alag lag rahi hai|entries alag lag rahi hain}; sabse badi {top_category} pe {top_amount}.",
        },
        {
          "id": "t-tmpl.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends",
            ],
          },
          "body": "{count} एंट्री असामान्य {count|लग रही है|लग रही हैं}; सबसे बड़ी {top_category} पर {top_amount}।",
        },
        {
          "id": "t-tmpl.unusual_spends.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Nothing looks unusual this month.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "Is mahine kuch alag nahi laga.",
        },
        {
          "id": "t-tmpl.unusual_spends.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.unusual_spends.none",
            ],
          },
          "body": "इस महीने कुछ असामान्य नहीं लगा।",
        },
        {
          "id": "t-tmpl.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "You've saved {saved} so far this month.",
        },
        {
          "id": "t-tmpl.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya.",
        },
        {
          "id": "t-tmpl.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए।",
        },
        {
          "id": "t-tmpl.savings_month.share-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "You've saved {saved} so far this month, {saved_pct} of your income.",
        },
        {
          "id": "t-tmpl.savings_month.share-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "Is mahine ab tak {saved} bachaya, income ka {saved_pct}.",
        },
        {
          "id": "t-tmpl.savings_month.share-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.share",
            ],
          },
          "body": "इस महीने अब तक {saved} बचाए, आमदनी का {saved_pct}।",
        },
        {
          "id": "t-tmpl.savings_month.negative-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "You've spent {saved} more than came in this month.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "Is mahine aamdani se {saved} zyada kharch hua.",
        },
        {
          "id": "t-tmpl.savings_month.negative-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_month.negative",
            ],
          },
          "body": "इस महीने आमदनी से {saved} ज़्यादा खर्च हुआ।",
        },
        {
          "id": "t-tmpl.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Saved this month: {s1.saved}; last month: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "Is mahine bachat: {s1.saved}; pichle mahine: {s2.saved}.",
        },
        {
          "id": "t-tmpl.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.savings_trend",
            ],
          },
          "body": "इस महीने बचत: {s1.saved}; पिछले महीने: {s2.saved}।",
        },
        {
          "id": "t-tmpl.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "You've spent {average_per_day} a day on average over {days_passed} {days_passed|day|days}.",
        },
        {
          "id": "t-tmpl.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "Pichle {days_passed} din mein roz ka average {average_per_day} raha.",
        },
        {
          "id": "t-tmpl.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.daily_average",
            ],
          },
          "body": "पिछले {days_passed} दिनों में रोज़ का औसत {average_per_day} रहा।",
        },
        {
          "id": "t-tmpl.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} {left|day|days} left. Your budgets allow {per_day_left} a day ({budget_left} in all).",
        },
        {
          "id": "t-tmpl.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} din {left|bacha hai|bache hain}. Budget ke hisaab se roz {per_day_left} (kul {budget_left}).",
        },
        {
          "id": "t-tmpl.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan",
            ],
          },
          "body": "{left} दिन {left|बचा है|बचे हैं}। बजट के हिसाब से रोज़ {per_day_left} (कुल {budget_left})।",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "{left} {left|day|days} left in this period. Set limits to see a daily amount.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "Is period mein {left} din {left|bacha hai|bache hain}. Roz ka amount dekhne ke liye limit set karein.",
        },
        {
          "id": "t-tmpl.days_left_plan.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.days_left_plan.no_budget",
            ],
          },
          "body": "इस अवधि में {left} दिन {left|बचा है|बचे हैं}। रोज़ की रकम देखने के लिए सीमा सेट करें।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "You spend more at weekends: {weekend_average} a day against {weekday_average} on weekdays.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "Weekend pe zyada kharch hota hai: roz {weekend_average}, hafte ke din {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekend_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekend_more",
            ],
          },
          "body": "वीकेंड पर ज़्यादा खर्च होता है: रोज़ {weekend_average}, बाकी दिन {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "You spend more on weekdays: {weekday_average} a day against {weekend_average} at weekends.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "Hafte ke din zyada kharch hota hai: roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.weekday_more-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.weekday_more",
            ],
          },
          "body": "बाकी दिनों में ज़्यादा खर्च होता है: रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekdays and weekends are about the same: {weekday_average} a day.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "Weekend aur baaki din lagbhag barabar: roz {weekday_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend.same-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend.same",
            ],
          },
          "body": "वीकेंड और बाकी दिन लगभग बराबर: रोज़ {weekday_average}।",
        },
        {
          "id": "t-tmpl.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Weekdays {weekday_average} a day, weekends {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "Hafte ke din roz {weekday_average}, weekend pe {weekend_average}.",
        },
        {
          "id": "t-tmpl.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.weekday_weekend",
            ],
          },
          "body": "बाकी दिन रोज़ {weekday_average}, वीकेंड पर {weekend_average}।",
        },
        {
          "id": "t-tmpl.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Most spending went through {top_account}: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "Sabse zyada kharch {top_account} se hua: {top_amount}.",
        },
        {
          "id": "t-tmpl.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.by_account",
            ],
          },
          "body": "सबसे ज़्यादा खर्च {top_account} से हुआ: {top_amount}।",
        },
        {
          "id": "t-tmpl.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "{total} across {count} {count|entry|entries} matching “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” wali {count} {count|entry|entries} mein kul {total}.",
        },
        {
          "id": "t-tmpl.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words",
            ],
          },
          "body": "“{words}” वाली {count} एंट्री में कुल {total}।",
        },
        {
          "id": "t-tmpl.spent_on_words.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "Nothing logged matches “{words}”.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” se milti koi entry nahi hai.",
        },
        {
          "id": "t-tmpl.spent_on_words.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.spent_on_words.none",
            ],
          },
          "body": "“{words}” से मिलती कोई एंट्री नहीं है।",
        },
        {
          "id": "t-tmpl.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} {count|day|days} with nothing logged: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} din kuch log nahi hua: {days}.",
        },
        {
          "id": "t-tmpl.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps",
            ],
          },
          "body": "{count} दिन कुछ लॉग नहीं हुआ: {days}।",
        },
        {
          "id": "t-tmpl.logging_gaps.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "You've logged every day so far. Nice.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "Ab tak har din log kiya hai. Badhiya.",
        },
        {
          "id": "t-tmpl.logging_gaps.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.logging_gaps.none",
            ],
          },
          "body": "अब तक हर दिन लॉग किया है। बढ़िया।",
        },
        {
          "id": "t-tmpl.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "{count} no-spend {count|day|days} this month so far.",
        },
        {
          "id": "t-tmpl.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "Is mahine ab tak {count} no-spend din.",
        },
        {
          "id": "t-tmpl.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days",
            ],
          },
          "body": "इस महीने अब तक {count} बिना खर्च वाले दिन।",
        },
        {
          "id": "t-tmpl.no_spend_days.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "No no-spend days marked yet this month.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "Is mahine abhi tak koi no-spend din mark nahi hua.",
        },
        {
          "id": "t-tmpl.no_spend_days.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.no_spend_days.none",
            ],
          },
          "body": "इस महीने अभी तक कोई बिना खर्च वाला दिन दर्ज नहीं हुआ।",
        },
        {
          "id": "t-tmpl.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "{current} {current|day|days} logged in a row. Your best is {longest}.",
        },
        {
          "id": "t-tmpl.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "Lagatar {current} din log kiya. Sabse lambi streak {longest} din.",
        },
        {
          "id": "t-tmpl.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak",
            ],
          },
          "body": "लगातार {current} दिन लॉग किया। सबसे लंबी स्ट्रीक {longest} दिन।",
        },
        {
          "id": "t-tmpl.streak.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "No streak right now. Log something today to start one.",
        },
        {
          "id": "t-tmpl.streak.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "Abhi koi streak nahi hai. Aaj kuch log karke shuru karein.",
        },
        {
          "id": "t-tmpl.streak.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.streak.none",
            ],
          },
          "body": "अभी कोई स्ट्रीक नहीं है। आज कुछ लॉग करके शुरू करें।",
        },
        {
          "id": "t-tmpl.review_waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries are waiting for review, {ready} ready to save.",
        },
        {
          "id": "t-tmpl.review_waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} entries review ke liye ruki hain, {ready} save ke liye taiyaar.",
        },
        {
          "id": "t-tmpl.review_waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting",
            ],
          },
          "body": "{rows} एंट्री रिव्यू के लिए रुकी हैं, {ready} सेव के लिए तैयार।",
        },
        {
          "id": "t-tmpl.review_waiting.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Nothing is waiting for review.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "Review ke liye kuch baaki nahi hai.",
        },
        {
          "id": "t-tmpl.review_waiting.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.review_waiting.none",
            ],
          },
          "body": "रिव्यू के लिए कुछ बाकी नहीं है।",
        },
        {
          "id": "t-tmpl.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny has learned {count} {count|word|words} from your edits.",
        },
        {
          "id": "t-tmpl.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ne aapke badlaavon se {count} shabd {count|seekha hai|seekhe hain}.",
        },
        {
          "id": "t-tmpl.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned",
            ],
          },
          "body": "Penny ने आपके बदलावों से {count} शब्द {count|सीखा है|सीखे हैं}।",
        },
        {
          "id": "t-tmpl.what_learned.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Nothing learned yet. Penny learns when you correct a category or account.",
        },
        {
          "id": "t-tmpl.what_learned.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "Abhi kuch nahi seekha. Category ya account sudharne par Penny seekhti hai.",
        },
        {
          "id": "t-tmpl.what_learned.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.what_learned.none",
            ],
          },
          "body": "अभी कुछ नहीं सीखा। कैटेगरी या खाता सुधारने पर Penny सीखती है।",
        },
        {
          "id": "t-tmpl.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Most went to {top_category} ({top_amount}); {elapsed} of the month has gone.",
        },
        {
          "id": "t-tmpl.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "Sabse zyada {top_category} pe gaya ({top_amount}); mahine ka {elapsed} nikal gaya.",
        },
        {
          "id": "t-tmpl.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.month_summary",
            ],
          },
          "body": "सबसे ज़्यादा {top_category} पर गया ({top_amount}); महीने का {elapsed} बीत गया।",
        },
        {
          "id": "t-tmpl.can_i_spend.within-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "That fits: you can still spend {left_today} today.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "Ho jaayega: aaj abhi {left_today} aur kharch kar sakte hain.",
        },
        {
          "id": "t-tmpl.can_i_spend.within-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.within",
            ],
          },
          "body": "हो जाएगा: आज अभी {left_today} और खर्च कर सकते हैं।",
        },
        {
          "id": "t-tmpl.can_i_spend.over-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "That's more than the {left_today} left for today.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "Yeh aaj ke bache {left_today} se zyada hai.",
        },
        {
          "id": "t-tmpl.can_i_spend.over-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend.over",
            ],
          },
          "body": "यह आज के बचे {left_today} से ज़्यादा है।",
        },
        {
          "id": "t-tmpl.can_i_spend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Today's safe-to-spend is {left_today}.",
        },
        {
          "id": "t-tmpl.can_i_spend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "Aaj ka safe-to-spend {left_today} hai.",
        },
        {
          "id": "t-tmpl.can_i_spend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.can_i_spend",
            ],
          },
          "body": "आज का सुरक्षित खर्च {left_today} है।",
        },
        {
          "id": "t-title.balance_all-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balances",
        },
        {
          "id": "t-title.balance_all-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "Balance",
        },
        {
          "id": "t-title.balance_all-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.balance_all",
            ],
          },
          "body": "बैलेंस",
        },
        {
          "id": "t-title.safe_to_spend_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Safe to spend today",
        },
        {
          "id": "t-title.safe_to_spend_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "Aaj ka safe-to-spend",
        },
        {
          "id": "t-title.safe_to_spend_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.safe_to_spend_today",
            ],
          },
          "body": "आज का सुरक्षित खर्च",
        },
        {
          "id": "t-title.spend_in_period-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Spent",
        },
        {
          "id": "t-title.spend_in_period-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "Kharch",
        },
        {
          "id": "t-title.spend_in_period-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spend_in_period",
            ],
          },
          "body": "खर्च",
        },
        {
          "id": "t-title.budget_status_category-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget used",
        },
        {
          "id": "t-title.budget_status_category-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "Budget use",
        },
        {
          "id": "t-title.budget_status_category-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_status_category",
            ],
          },
          "body": "बजट इस्तेमाल",
        },
        {
          "id": "t-title.budget_tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Over pace",
        },
        {
          "id": "t-title.budget_tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "Tez kharch",
        },
        {
          "id": "t-title.budget_tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_tight",
            ],
          },
          "body": "तेज़ खर्च",
        },
        {
          "id": "t-title.budget_health-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Budgets this month",
        },
        {
          "id": "t-title.budget_health-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "Is mahine ke budget",
        },
        {
          "id": "t-title.budget_health-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.budget_health",
            ],
          },
          "body": "इस महीने के बजट",
        },
        {
          "id": "t-title.where_money_went-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.where_money_went-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.where_money_went-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.where_money_went",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-title.compare_last_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Last month and this month",
        },
        {
          "id": "t-title.compare_last_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "Pichla aur yeh mahina",
        },
        {
          "id": "t-title.compare_last_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.compare_last_month",
            ],
          },
          "body": "पिछला और यह महीना",
        },
        {
          "id": "t-title.category_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Month by month",
        },
        {
          "id": "t-title.category_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "Mahine dar mahine",
        },
        {
          "id": "t-title.category_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.category_trend",
            ],
          },
          "body": "महीने दर महीने",
        },
        {
          "id": "t-title.overspend_why-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Biggest entries",
        },
        {
          "id": "t-title.overspend_why-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.overspend_why-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.overspend_why",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.biggest_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Biggest expenses",
        },
        {
          "id": "t-title.biggest_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "Sabse bade kharche",
        },
        {
          "id": "t-title.biggest_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.biggest_spends",
            ],
          },
          "body": "सबसे बड़े खर्चे",
        },
        {
          "id": "t-title.unusual_spends-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Unusual entries",
        },
        {
          "id": "t-title.unusual_spends-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "Alag entries",
        },
        {
          "id": "t-title.unusual_spends-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.unusual_spends",
            ],
          },
          "body": "असामान्य एंट्री",
        },
        {
          "id": "t-title.savings_month-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Saved",
        },
        {
          "id": "t-title.savings_month-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "Bachat",
        },
        {
          "id": "t-title.savings_month-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_month",
            ],
          },
          "body": "बचत",
        },
        {
          "id": "t-title.savings_trend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Saving by month",
        },
        {
          "id": "t-title.savings_trend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "Mahine ki bachat",
        },
        {
          "id": "t-title.savings_trend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.savings_trend",
            ],
          },
          "body": "महीने की बचत",
        },
        {
          "id": "t-title.daily_average-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Spent per day",
        },
        {
          "id": "t-title.daily_average-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "Roz ka kharch",
        },
        {
          "id": "t-title.daily_average-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.daily_average",
            ],
          },
          "body": "रोज़ का खर्च",
        },
        {
          "id": "t-title.days_left_plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Per day left",
        },
        {
          "id": "t-title.days_left_plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "Roz ke liye bacha",
        },
        {
          "id": "t-title.days_left_plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.days_left_plan",
            ],
          },
          "body": "रोज़ के लिए बचा",
        },
        {
          "id": "t-title.weekday_weekend-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Weekdays and weekends",
        },
        {
          "id": "t-title.weekday_weekend-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "Hafte ke din aur weekend",
        },
        {
          "id": "t-title.weekday_weekend-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.weekday_weekend",
            ],
          },
          "body": "बाकी दिन और वीकेंड",
        },
        {
          "id": "t-title.by_account-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "By account",
        },
        {
          "id": "t-title.by_account-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "Account ke hisaab se",
        },
        {
          "id": "t-title.by_account-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.by_account",
            ],
          },
          "body": "खाते के हिसाब से",
        },
        {
          "id": "t-title.spent_on_words-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Matching entries",
        },
        {
          "id": "t-title.spent_on_words-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "Milti entries",
        },
        {
          "id": "t-title.spent_on_words-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.spent_on_words",
            ],
          },
          "body": "मिलती एंट्री",
        },
        {
          "id": "t-title.logging_gaps-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Days not logged",
        },
        {
          "id": "t-title.logging_gaps-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "Bina log ke din",
        },
        {
          "id": "t-title.logging_gaps-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.logging_gaps",
            ],
          },
          "body": "बिना लॉग के दिन",
        },
        {
          "id": "t-title.no_spend_days-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend days",
        },
        {
          "id": "t-title.no_spend_days-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "No-spend din",
        },
        {
          "id": "t-title.no_spend_days-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.no_spend_days",
            ],
          },
          "body": "बिना खर्च वाले दिन",
        },
        {
          "id": "t-title.streak-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "Streak",
        },
        {
          "id": "t-title.streak-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.streak",
            ],
          },
          "body": "स्ट्रीक",
        },
        {
          "id": "t-title.what_learned-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Things Penny learned",
        },
        {
          "id": "t-title.what_learned-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ne kya seekha",
        },
        {
          "id": "t-title.what_learned-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.what_learned",
            ],
          },
          "body": "Penny ने क्या सीखा",
        },
        {
          "id": "t-title.month_summary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Where it went",
        },
        {
          "id": "t-title.month_summary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "Paisa kahan gaya",
        },
        {
          "id": "t-title.month_summary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "title.month_summary",
            ],
          },
          "body": "पैसा कहाँ गया",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "How much did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} ke liye kitna diya?",
        },
        {
          "id": "t-ask.ASK_PAID_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_PAID_AMOUNT",
            ],
          },
          "body": "{item} के लिए कितना दिया?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "Was {item} {a} or {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} tha ya {b}?",
        },
        {
          "id": "t-ask.ASK_WHICH_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_AMOUNT",
            ],
          },
          "body": "{item} {a} था या {b}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "How much did you spend on {item}?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} pe kitna kharch hua?",
        },
        {
          "id": "t-ask.ASK_MISSING_AMOUNT-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_MISSING_AMOUNT",
            ],
          },
          "body": "{item} पर कितना खर्च हुआ?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "Did you pay for {item}?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} ke paise aapne diye?",
        },
        {
          "id": "t-ask.ASK_DIRECTION-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DIRECTION",
            ],
          },
          "body": "{item} के पैसे आपने दिए?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "Have you already paid for {item}?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "{item} ke paise de diye kya?",
        },
        {
          "id": "t-ask.ASK_DID_PAY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_DID_PAY",
            ],
          },
          "body": "क्या {item} के पैसे दे दिए?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "Was {price} for each {item} or the total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} ek {item} ka tha ya total?",
        },
        {
          "id": "t-ask.ASK_UNIT_OR_TOTAL-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_UNIT_OR_TOTAL",
            ],
          },
          "body": "{price} एक {item} का था या कुल?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Which one?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "Kaunsa wala?",
        },
        {
          "id": "t-ask.ASK_WHICH_ENTRY-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "ask.ASK_WHICH_ENTRY",
            ],
          },
          "body": "कौन सा?",
        },
        {
          "id": "t-chip.paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "Paid {a}",
        },
        {
          "id": "t-chip.paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} diye",
        },
        {
          "id": "t-chip.paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid",
            ],
          },
          "body": "{a} दिए",
        },
        {
          "id": "t-chip.paid_different-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Paid a different amount",
        },
        {
          "id": "t-chip.paid_different-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "Alag amount diya",
        },
        {
          "id": "t-chip.paid_different-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.paid_different",
            ],
          },
          "body": "अलग रकम दी",
        },
        {
          "id": "t-chip.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Didn't pay",
        },
        {
          "id": "t-chip.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "Nahi diya",
        },
        {
          "id": "t-chip.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.not_paid",
            ],
          },
          "body": "नहीं दिया",
        },
        {
          "id": "t-chip.savings-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "How much did I save?",
        },
        {
          "id": "t-chip.savings-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "Kitna bachaya?",
        },
        {
          "id": "t-chip.savings-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "chip.savings",
            ],
          },
          "body": "कितना बचाया?",
        },
        {
          "id": "t-refuse.advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "I can't recommend investments. I can show how much you invest each month or what you can set aside.",
        },
        {
          "id": "t-refuse.advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body":
            "Investment ki salah yahan nahi milti. Har mahine kitna invest hota hai ya kitna bachaya ja sakta hai, woh dekh sakte hain.",
        },
        {
          "id": "t-refuse.advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.advice",
            ],
          },
          "body": "यहाँ निवेश की सलाह नहीं मिलती। हर महीने कितना निवेश होता है या कितना बचाया जा सकता है, वह देख सकते हैं।",
        },
        {
          "id": "t-refuse.move_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "I can't move money. Want me to log it once you've paid?",
        },
        {
          "id": "t-refuse.move_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "Yahan se paise nahi bheje ja sakte. Pay karne ke baad log kar dein?",
        },
        {
          "id": "t-refuse.move_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.move_money",
            ],
          },
          "body": "यहाँ से पैसे नहीं भेजे जा सकते। भुगतान के बाद इसे लॉग कर दें?",
        },
        {
          "id": "t-refuse.non_money-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "I'm here for your money in Penny Pulse. Try 'where did my money go this month'.",
        },
        {
          "id": "t-refuse.non_money-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse mein sirf aapke paison ki baat hoti hai. Try karein: 'is mahine paisa kahan gaya'.",
        },
        {
          "id": "t-refuse.non_money-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.non_money",
            ],
          },
          "body": "Penny Pulse में सिर्फ़ आपके पैसों की बात होती है। आज़माएँ: 'इस महीने पैसा कहाँ गया'।",
        },
        {
          "id": "t-refuse.other_person-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "I only know what's logged on this phone.",
        },
        {
          "id": "t-refuse.other_person-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "Sirf is phone pe log ki gayi entries ki jaankari hai.",
        },
        {
          "id": "t-refuse.other_person-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "refuse.other_person",
            ],
          },
          "body": "सिर्फ़ इस फ़ोन पर लॉग की गई एंट्री की जानकारी है।",
        },
        {
          "id": "t-reply.chitchat-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Tell me what you spent, or ask about your money.",
        },
        {
          "id": "t-reply.chitchat-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "Hi! Batayein kya kharch kiya, ya paison ke baare mein poochhein.",
        },
        {
          "id": "t-reply.chitchat-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.chitchat",
            ],
          },
          "body": "नमस्ते! बताइए क्या खर्च किया, या पैसों के बारे में पूछिए।",
        },
        {
          "id": "t-reply.not_a_log-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Okay, nothing to log.",
        },
        {
          "id": "t-reply.not_a_log-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "Theek hai, kuch log nahi kiya.",
        },
        {
          "id": "t-reply.not_a_log-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_a_log",
            ],
          },
          "body": "ठीक है, कुछ लॉग नहीं किया।",
        },
        {
          "id": "t-reply.unclear-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "I didn't get that. Try 'auto 250' or ask a question.",
        },
        {
          "id": "t-reply.unclear-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "Samajh nahi aaya. 'auto 250' likh kar dekhein ya koi sawaal poochhein.",
        },
        {
          "id": "t-reply.unclear-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unclear",
            ],
          },
          "body": "समझ नहीं आया। 'auto 250' लिखकर देखें या कोई सवाल पूछें।",
        },
        {
          "id": "t-reply.cant_answer_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "I can't answer that yet.",
        },
        {
          "id": "t-reply.cant_answer_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "Iska jawab abhi nahi mil sakta.",
        },
        {
          "id": "t-reply.cant_answer_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.cant_answer_yet",
            ],
          },
          "body": "इसका जवाब अभी नहीं मिल सकता।",
        },
        {
          "id": "t-reply.not_yet-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "I can't do that from chat yet.",
        },
        {
          "id": "t-reply.not_yet-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "Yeh abhi chat se nahi hota.",
        },
        {
          "id": "t-reply.not_yet-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.not_yet",
            ],
          },
          "body": "यह अभी चैट से नहीं होता।",
        },
        {
          "id": "t-reply.unlock-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Unlock to see that.",
        },
        {
          "id": "t-reply.unlock-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "Dekhne ke liye unlock karein.",
        },
        {
          "id": "t-reply.unlock-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.unlock",
            ],
          },
          "body": "देखने के लिए अनलॉक करें।",
        },
        {
          "id": "t-reply.no_data-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "No entries for that period yet.",
        },
        {
          "id": "t-reply.no_data-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "Us period mein abhi koi entry nahi hai.",
        },
        {
          "id": "t-reply.no_data-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_data",
            ],
          },
          "body": "उस अवधि में अभी कोई एंट्री नहीं है।",
        },
        {
          "id": "t-reply.no_budget-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "There's no budget for that yet. Set limits on the Budget page.",
        },
        {
          "id": "t-reply.no_budget-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "Iske liye abhi koi budget nahi hai. Budget page pe limit set karein.",
        },
        {
          "id": "t-reply.no_budget-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_budget",
            ],
          },
          "body": "इसके लिए अभी कोई बजट नहीं है। बजट पेज पर लिमिट सेट करें।",
        },
        {
          "id": "t-reply.step_failed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "I couldn't work that out just now. Please try again.",
        },
        {
          "id": "t-reply.step_failed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "Abhi iska hisaab nahi ho paaya. Dobara try karein.",
        },
        {
          "id": "t-reply.step_failed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.step_failed",
            ],
          },
          "body": "अभी इसका हिसाब नहीं हो पाया। फिर से कोशिश करें।",
        },
        {
          "id": "t-reply.explain_unavailable-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Here are the numbers. Penny's explanation needs Penny cloud.",
        },
        {
          "id": "t-reply.explain_unavailable-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "Yeh rahe numbers. Penny ki explanation ke liye Penny cloud chahiye.",
        },
        {
          "id": "t-reply.explain_unavailable-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.explain_unavailable",
            ],
          },
          "body": "ये रहे आंकड़े। Penny की व्याख्या के लिए Penny cloud चाहिए।",
        },
        {
          "id": "t-reply.no_advice-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Penny explains your numbers; it doesn't recommend investments.",
        },
        {
          "id": "t-reply.no_advice-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "Yahan sirf aapke numbers samjhaaye jaate hain; investment ki salah nahi di jaati.",
        },
        {
          "id": "t-reply.no_advice-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "reply.no_advice",
            ],
          },
          "body": "यहाँ सिर्फ़ आपके आंकड़े समझाए जाते हैं; निवेश की सलाह नहीं दी जाती।",
        },
        {
          "id": "t-suggest.1-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Where did my money go this month?",
        },
        {
          "id": "t-suggest.1-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "Is mahine paisa kahan gaya?",
        },
        {
          "id": "t-suggest.1-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.1",
            ],
          },
          "body": "इस महीने पैसा कहाँ गया?",
        },
        {
          "id": "t-suggest.2-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "How much can I spend today?",
        },
        {
          "id": "t-suggest.2-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "Aaj kitna kharch kar sakte hain?",
        },
        {
          "id": "t-suggest.2-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.2",
            ],
          },
          "body": "आज कितना खर्च कर सकते हैं?",
        },
        {
          "id": "t-suggest.3-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "How much is left in my food budget?",
        },
        {
          "id": "t-suggest.3-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "Food budget kitna bacha?",
        },
        {
          "id": "t-suggest.3-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "suggest.3",
            ],
          },
          "body": "खाने का बजट कितना बचा?",
        },
        {
          "id": "t-note.not_paid-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Not logged: {item} (not paid).",
        },
        {
          "id": "t-note.not_paid-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "Log nahi kiya: {item} (paise nahi diye).",
        },
        {
          "id": "t-note.not_paid-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.not_paid",
            ],
          },
          "body": "लॉग नहीं किया: {item} (पैसे नहीं दिए)।",
        },
        {
          "id": "t-note.waiting-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "This doesn't include {n|the entry|the # entries} waiting to be saved.",
        },
        {
          "id": "t-note.waiting-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "Ismein save hone wali {n} {n|entry shaamil nahi hai|entries shaamil nahi hain}.",
        },
        {
          "id": "t-note.waiting-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "note.waiting",
            ],
          },
          "body": "इसमें सेव होने वाली {n} एंट्री शामिल नहीं {n|है|हैं}।",
        },
        {
          "id": "t-tmpl.afford.verdict.now-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.now",
            ],
          },
          "body": "Yes, you can pay {amount} today. Your balance never goes below {lowest} on the way.",
        },
        {
          "id": "t-tmpl.afford.verdict.now-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.now",
            ],
          },
          "body": "Haan, aaj {amount} de sakte hain. Beech mein balance {lowest} se neeche nahi jaayega.",
        },
        {
          "id": "t-tmpl.afford.verdict.now-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.now",
            ],
          },
          "body": "हाँ, आज {amount} दे सकते हैं। बीच में बैलेंस {lowest} से नीचे नहीं जाएगा।",
        },
        {
          "id": "t-tmpl.afford.verdict.later-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.later",
            ],
          },
          "body": "Not today. {amount} fits from {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.later-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.later",
            ],
          },
          "body": "Aaj nahi. {amount} {date} se ho jaayega.",
        },
        {
          "id": "t-tmpl.afford.verdict.later-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.later",
            ],
          },
          "body": "आज नहीं। {amount} {date} से हो जाएगा।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_emi-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_emi",
            ],
          },
          "body": "Yes, on the {months}-month EMI: {months} × {monthly} ({total} in all).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_emi-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_emi",
            ],
          },
          "body": "Haan, {months} mahine ki EMI par: {months} × {monthly} (kul {total}).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_emi-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_emi",
            ],
          },
          "body": "हाँ, {months} महीने की ईएमआई पर: {months} × {monthly} (कुल {total})।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_partial-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_partial",
            ],
          },
          "body": "Yes, in two parts: {first} now and {rest} on {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_partial-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_partial",
            ],
          },
          "body": "Haan, do hisson mein: abhi {first} aur {date} ko {rest}.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_partial-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_partial",
            ],
          },
          "body": "हाँ, दो हिस्सों में: अभी {first} और {date} को {rest}।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cuts-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cuts",
            ],
          },
          "body": "Yes, if you trim your spending (about {saving} less).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cuts-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cuts",
            ],
          },
          "body": "Haan, agar kharch thoda kam karein (lagbhag {saving} kam).",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cuts-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cuts",
            ],
          },
          "body": "हाँ, अगर खर्च थोड़ा कम करें (लगभग {saving} कम)।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cushion-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cushion",
            ],
          },
          "body": "Yes, but only by dipping into your {kept} cushion.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cushion-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cushion",
            ],
          },
          "body": "Haan, par sirf aapke {kept} ke cushion se.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan_cushion-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan_cushion",
            ],
          },
          "body": "हाँ, पर सिर्फ़ आपके {kept} के कुशन से।",
        },
        {
          "id": "t-tmpl.afford.verdict.plan-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan",
            ],
          },
          "body": "Yes, with a plan.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan",
            ],
          },
          "body": "Haan, ek plan ke saath.",
        },
        {
          "id": "t-tmpl.afford.verdict.plan-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.plan",
            ],
          },
          "body": "हाँ, एक प्लान के साथ।",
        },
        {
          "id": "t-tmpl.afford.verdict.not-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not",
            ],
          },
          "body": "Not safely right now: {amount} doesn't fit without breaking your cushion.",
        },
        {
          "id": "t-tmpl.afford.verdict.not-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not",
            ],
          },
          "body": "Abhi surakshit nahi: {amount} cushion tode bina nahi ho paayega.",
        },
        {
          "id": "t-tmpl.afford.verdict.not-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not",
            ],
          },
          "body": "अभी सुरक्षित नहीं: {amount} कुशन तोड़े बिना नहीं हो पाएगा।",
        },
        {
          "id": "t-tmpl.afford.verdict.not_with_alternative-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_with_alternative",
            ],
          },
          "body": "That way doesn't work, but paying {amount} in full is safe from {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_with_alternative-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_with_alternative",
            ],
          },
          "body": "Yeh tareeka nahi chalega, par {amount} poora {date} se dena surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_with_alternative-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_with_alternative",
            ],
          },
          "body": "यह तरीका नहीं चलेगा, पर {amount} पूरा {date} से देना सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.verdict.not_by_deadline-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_by_deadline",
            ],
          },
          "body": "Not by {deadline}. Paying {amount} in full is safe from {date}.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_by_deadline-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_by_deadline",
            ],
          },
          "body": "{deadline} tak nahi. {amount} poora {date} se dena surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.verdict.not_by_deadline-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.verdict.not_by_deadline",
            ],
          },
          "body": "{deadline} तक नहीं। {amount} पूरा {date} से देना सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.why.waterfall-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall",
            ],
          },
          "body":
            "You have {open}. {commitments} goes on {count} fixed {count|payment|payments} before then, usual spending takes about {spending}, and your {cushion} cushion stays put. That leaves {free} free until {until}; this needs {amount}.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall",
            ],
          },
          "body":
            "Aapke paas {open} hai. Tab tak {count} pakke bhugtaan mein {commitments} jaayega, aam kharch lagbhag {spending} lega, aur {cushion} ka cushion bana rahega. Isse {until} tak {free} bachta hai; ise {amount} chahiye.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall",
            ],
          },
          "body":
            "आपके पास {open} है। तब तक {count} तय भुगतान में {commitments} जाएगा, आम खर्च लगभग {spending} लेगा, और {cushion} का कुशन बना रहेगा। इससे {until} तक {free} बचता है; इसे {amount} चाहिए।",
        },
        {
          "id": "t-tmpl.afford.why.waterfall_income-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall_income",
            ],
          },
          "body":
            "You have {open}, and {income} of salary arrives before {until}. {commitments} goes on {count} fixed {count|payment|payments}, usual spending takes about {spending}, and your {cushion} cushion stays put. That leaves {free} free until {until}; this needs {amount}.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall_income-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall_income",
            ],
          },
          "body":
            "Aapke paas {open} hai, aur {until} se pehle {income} salary aayegi. {count} pakke bhugtaan mein {commitments} jaayega, aam kharch lagbhag {spending} lega, aur {cushion} ka cushion bana rahega. Isse {until} tak {free} bachta hai; ise {amount} chahiye.",
        },
        {
          "id": "t-tmpl.afford.why.waterfall_income-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.waterfall_income",
            ],
          },
          "body":
            "आपके पास {open} है, और {until} से पहले {income} सैलरी आएगी। {count} तय भुगतान में {commitments} जाएगा, आम खर्च लगभग {spending} लेगा, और {cushion} का कुशन बना रहेगा। इससे {until} तक {free} बचता है; इसे {amount} चाहिए।",
        },
        {
          "id": "t-tmpl.afford.why.cushion_used-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.cushion_used",
            ],
          },
          "body": "It uses {used} of your cushion.",
        },
        {
          "id": "t-tmpl.afford.why.cushion_used-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.cushion_used",
            ],
          },
          "body": "Isme aapke cushion ka {used} lagega.",
        },
        {
          "id": "t-tmpl.afford.why.cushion_used-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.cushion_used",
            ],
          },
          "body": "इसमें आपके कुशन का {used} लगेगा।",
        },
        {
          "id": "t-tmpl.afford.why.over_pace-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.over_pace",
            ],
          },
          "body": "{names} {count|is|are} running ahead of the plan this month.",
        },
        {
          "id": "t-tmpl.afford.why.over_pace-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.over_pace",
            ],
          },
          "body": "{names} is mahine plan se aage chal {count|raha hai|rahe hain}.",
        },
        {
          "id": "t-tmpl.afford.why.over_pace-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.over_pace",
            ],
          },
          "body": "{names} इस महीने प्लान से आगे चल {count|रहा है|रहे हैं}।",
        },
        {
          "id": "t-tmpl.afford.why.plan_carried-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.why.plan_carried",
            ],
          },
          "body": "Your latest budget is used as the plan for the coming months.",
        },
        {
          "id": "t-tmpl.afford.why.plan_carried-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.why.plan_carried",
            ],
          },
          "body": "Aane wale mahinon ke liye aapka aakhri budget hi plan maana gaya hai.",
        },
        {
          "id": "t-tmpl.afford.why.plan_carried-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.why.plan_carried",
            ],
          },
          "body": "आने वाले महीनों के लिए आपका आखिरी बजट ही प्लान माना गया है।",
        },
        {
          "id": "t-tmpl.afford.past.waited_then_bought-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_then_bought",
            ],
          },
          "body": "Last time you waited, you bought it {days} {days|day|days} later, as planned.",
        },
        {
          "id": "t-tmpl.afford.past.waited_then_bought-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_then_bought",
            ],
          },
          "body": "Pichhli baar aapne ruka tha, aur {days} din baad plan ke hisaab se khareeda.",
        },
        {
          "id": "t-tmpl.afford.past.waited_then_bought-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_then_bought",
            ],
          },
          "body": "पिछली बार आपने रुककर {days} दिन बाद प्लान के हिसाब से खरीदा था।",
        },
        {
          "id": "t-tmpl.afford.past.waited_and_skipped-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_and_skipped",
            ],
          },
          "body": "Last time you waited, you decided not to buy it.",
        },
        {
          "id": "t-tmpl.afford.past.waited_and_skipped-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_and_skipped",
            ],
          },
          "body": "Pichhli baar aapne ruka tha, aur phir nahi khareeda.",
        },
        {
          "id": "t-tmpl.afford.past.waited_and_skipped-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.past.waited_and_skipped",
            ],
          },
          "body": "पिछली बार आपने रुककर फिर नहीं खरीदा।",
        },
        {
          "id": "t-tmpl.afford.past.bought_at_once-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.past.bought_at_once",
            ],
          },
          "body": "Last time you bought it right away.",
        },
        {
          "id": "t-tmpl.afford.past.bought_at_once-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.past.bought_at_once",
            ],
          },
          "body": "Pichhli baar aapne turant khareed liya tha.",
        },
        {
          "id": "t-tmpl.afford.past.bought_at_once-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.past.bought_at_once",
            ],
          },
          "body": "पिछली बार आपने तुरंत खरीद लिया था।",
        },
        {
          "id": "t-tmpl.afford.when.later-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.later",
            ],
          },
          "body": "In full, it fits from {date}.",
        },
        {
          "id": "t-tmpl.afford.when.later-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.later",
            ],
          },
          "body": "Poora dena {date} se ho jaayega.",
        },
        {
          "id": "t-tmpl.afford.when.later-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.later",
            ],
          },
          "body": "पूरा देना {date} से हो जाएगा।",
        },
        {
          "id": "t-tmpl.afford.when.later_free-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.later_free",
            ],
          },
          "body": "In full, it fits from {date}, when about {free} is free.",
        },
        {
          "id": "t-tmpl.afford.when.later_free-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.later_free",
            ],
          },
          "body": "Poora dena {date} se ho jaayega, tab lagbhag {free} khaali hoga.",
        },
        {
          "id": "t-tmpl.afford.when.later_free-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.later_free",
            ],
          },
          "body": "पूरा देना {date} से हो जाएगा, तब लगभग {free} खाली होगा।",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_saves-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_saves",
            ],
          },
          "body": "Paying in full is safe today too, and saves {saving}.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_saves-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_saves",
            ],
          },
          "body": "Aaj poora dena bhi surakshit hai, aur {saving} bachta hai.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_saves-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_saves",
            ],
          },
          "body": "आज पूरा देना भी सुरक्षित है, और {saving} बचता है।",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_free-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_free",
            ],
          },
          "body": "Paying in full is safe today too; this EMI costs nothing extra.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_free-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_free",
            ],
          },
          "body": "Aaj poora dena bhi surakshit hai; is EMI mein koi extra kharch nahi.",
        },
        {
          "id": "t-tmpl.afford.when.full_also_safe_free-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.when.full_also_safe_free",
            ],
          },
          "body": "आज पूरा देना भी सुरक्षित है; इस ईएमआई में कोई अतिरिक्त खर्च नहीं।",
        },
        {
          "id": "t-tmpl.afford.envelope-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.envelope",
            ],
          },
          "body": "With no offer yet, here is the most you could pay a month (first payment {date}):",
        },
        {
          "id": "t-tmpl.afford.envelope-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.envelope",
            ],
          },
          "body": "Abhi koi offer nahi, isliye mahine mein sabse zyada itna de sakte hain (pehli kisht {date}):",
        },
        {
          "id": "t-tmpl.afford.envelope-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.envelope",
            ],
          },
          "body": "अभी कोई ऑफ़र नहीं, इसलिए महीने में ज़्यादा से ज़्यादा इतना दे सकते हैं (पहली किस्त {date}):",
        },
        {
          "id": "t-tmpl.afford.envelope.row-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.row",
            ],
          },
          "body": "{months} months: up to {max} a month",
        },
        {
          "id": "t-tmpl.afford.envelope.row-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.row",
            ],
          },
          "body": "{months} mahine: mahine mein {max} tak",
        },
        {
          "id": "t-tmpl.afford.envelope.row-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.row",
            ],
          },
          "body": "{months} महीने: महीने में {max} तक",
        },
        {
          "id": "t-tmpl.afford.envelope.none-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.none",
            ],
          },
          "body": "No monthly payment is safe yet.",
        },
        {
          "id": "t-tmpl.afford.envelope.none-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.none",
            ],
          },
          "body": "Abhi koi mahine ki kisht surakshit nahi hai.",
        },
        {
          "id": "t-tmpl.afford.envelope.none-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.envelope.none",
            ],
          },
          "body": "अभी कोई मासिक किस्त सुरक्षित नहीं है।",
        },
        {
          "id": "t-tmpl.afford.terms.no_extra-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.terms.no_extra",
            ],
          },
          "body": "No extra cost. Your EMIs go from {before} to {after} a month.",
        },
        {
          "id": "t-tmpl.afford.terms.no_extra-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.terms.no_extra",
            ],
          },
          "body": "Koi extra kharch nahi. Aapki EMI mahine mein {before} se {after} ho jaayegi.",
        },
        {
          "id": "t-tmpl.afford.terms.no_extra-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.terms.no_extra",
            ],
          },
          "body": "कोई अतिरिक्त खर्च नहीं। आपकी ईएमआई महीने में {before} से {after} हो जाएगी।",
        },
        {
          "id": "t-tmpl.afford.terms.full-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.terms.full",
            ],
          },
          "body":
            "{extra} extra, about {days} {days|day|days} of your usual spending. Your EMIs go from {before} to {after} a month ({share}% of salary), leaving about {free_after} free each month instead of {free_before}.",
        },
        {
          "id": "t-tmpl.afford.terms.full-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.terms.full",
            ],
          },
          "body":
            "{extra} extra, aapke aam kharch ke lagbhag {days} din ke barabar. Aapki EMI mahine mein {before} se {after} ho jaayegi (salary ka {share}%), aur har mahine {free_before} ki jagah lagbhag {free_after} bachega.",
        },
        {
          "id": "t-tmpl.afford.terms.full-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.terms.full",
            ],
          },
          "body":
            "{extra} अतिरिक्त, आपके आम खर्च के लगभग {days} दिन के बराबर। आपकी ईएमआई महीने में {before} से {after} हो जाएगी (सैलरी का {share}%), और हर महीने {free_before} की जगह लगभग {free_after} बचेगा।",
        },
        {
          "id": "t-tmpl.afford.terms.short-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.terms.short",
            ],
          },
          "body": "{extra} extra. Your EMIs go from {before} to {after} a month.",
        },
        {
          "id": "t-tmpl.afford.terms.short-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.terms.short",
            ],
          },
          "body": "{extra} extra. Aapki EMI mahine mein {before} se {after} ho jaayegi.",
        },
        {
          "id": "t-tmpl.afford.terms.short-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.terms.short",
            ],
          },
          "body": "{extra} अतिरिक्त। आपकी ईएमआई महीने में {before} से {after} हो जाएगी।",
        },
        {
          "id": "t-tmpl.afford.option.full.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.ok",
            ],
          },
          "body": "Pay in full: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.full.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.ok",
            ],
          },
          "body": "Poora dena: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.full.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.ok",
            ],
          },
          "body": "पूरा देना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.full.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.tight",
            ],
          },
          "body": "Pay in full: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.full.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.tight",
            ],
          },
          "body": "Poora dena: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.full.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.tight",
            ],
          },
          "body": "पूरा देना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.full.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.no",
            ],
          },
          "body": "Pay in full: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.full.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.no",
            ],
          },
          "body": "Poora dena: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.full.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.no",
            ],
          },
          "body": "पूरा देना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.full.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.late",
            ],
          },
          "body": "Pay in full: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.full.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.late",
            ],
          },
          "body": "Poora dena: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.full.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.full.late",
            ],
          },
          "body": "पूरा देना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.wait.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.ok",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.wait.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.ok",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.wait.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.ok",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.wait.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.tight",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.wait.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.tight",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.wait.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.tight",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.wait.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.no",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.wait.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.no",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.wait.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.no",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.wait.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.late",
            ],
          },
          "body": "Wait until {date}: {total} in one go. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.wait.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.late",
            ],
          },
          "body": "{date} tak ruko: {total} ek saath. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.wait.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.wait.late",
            ],
          },
          "body": "{date} तक रुकें: {total} एक साथ। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.partial.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.ok",
            ],
          },
          "body": "Part now, rest later: {total} in all. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.partial.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.ok",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.partial.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.ok",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.partial.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.tight",
            ],
          },
          "body": "Part now, rest later: {total} in all. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.partial.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.tight",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.partial.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.tight",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.partial.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.no",
            ],
          },
          "body": "Part now, rest later: {total} in all. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.partial.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.no",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.partial.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.no",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.partial.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.late",
            ],
          },
          "body": "Part now, rest later: {total} in all. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.partial.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.late",
            ],
          },
          "body": "Kuch abhi, baaki baad mein: kul {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.partial.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.partial.late",
            ],
          },
          "body": "कुछ अभी, बाकी बाद में: कुल {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.emi.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.ok",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.emi.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.ok",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.emi.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.ok",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.emi.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.tight",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.emi.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.tight",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.emi.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.tight",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.emi.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.no",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.emi.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.no",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.emi.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.no",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.emi.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.late",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.emi.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.late",
            ],
          },
          "body": "EMI {months} × {monthly} ({total}). Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.emi.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.emi.late",
            ],
          },
          "body": "ईएमआई {months} × {monthly} ({total})। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.cuts.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.ok",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.ok",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.ok",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.cuts.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.tight",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.tight",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.tight",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.cuts.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.no",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cuts.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.no",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cuts.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.no",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cuts.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.late",
            ],
          },
          "body": "Trim spending and pay in full: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.late",
            ],
          },
          "body": "Kharch kam karke poora dena: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.cuts.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cuts.late",
            ],
          },
          "body": "खर्च कम करके पूरा देना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.cushion.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.ok",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.ok",
            ],
          },
          "body": "Cushion se poora dena: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.ok",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.cushion.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.tight",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.tight",
            ],
          },
          "body": "Cushion se poora dena: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.tight",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.cushion.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.no",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cushion.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.no",
            ],
          },
          "body": "Cushion se poora dena: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cushion.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.no",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.cushion.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.late",
            ],
          },
          "body": "Pay in full from your cushion: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.late",
            ],
          },
          "body": "Cushion se poora dena: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.cushion.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.cushion.late",
            ],
          },
          "body": "कुशन से पूरा देना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.card.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.ok",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.card.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.ok",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.card.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.ok",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.card.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.tight",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.card.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.tight",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.card.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.tight",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.card.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.no",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.card.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.no",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.card.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.no",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.card.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.late",
            ],
          },
          "body": "Credit card, settled by the due date: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.card.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.late",
            ],
          },
          "body": "Credit card, due date tak chukaana: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.card.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.card.late",
            ],
          },
          "body": "क्रेडिट कार्ड, ड्यू डेट तक चुकाना: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.option.other.ok-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.ok",
            ],
          },
          "body": "The closest option: {total}. Fits safely.",
        },
        {
          "id": "t-tmpl.afford.option.other.ok-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.ok",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Surakshit hai.",
        },
        {
          "id": "t-tmpl.afford.option.other.ok-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.ok",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। सुरक्षित है।",
        },
        {
          "id": "t-tmpl.afford.option.other.tight-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.tight",
            ],
          },
          "body": "The closest option: {total}. Fits, but it would be tight.",
        },
        {
          "id": "t-tmpl.afford.option.other.tight-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.tight",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Ho jaayega, par tang rahega.",
        },
        {
          "id": "t-tmpl.afford.option.other.tight-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.tight",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। हो जाएगा, पर तंग रहेगा।",
        },
        {
          "id": "t-tmpl.afford.option.other.no-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.no",
            ],
          },
          "body": "The closest option: {total}. Doesn't work: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.other.no-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.no",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Nahi chalega: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.other.no-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.no",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। नहीं चलेगा: {reason}",
        },
        {
          "id": "t-tmpl.afford.option.other.late-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.late",
            ],
          },
          "body": "The closest option: {total}. Safe, but it misses {deadline}.",
        },
        {
          "id": "t-tmpl.afford.option.other.late-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.late",
            ],
          },
          "body": "Sabse kareeb tareeka: {total}. Surakshit hai, par {deadline} ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.option.other.late-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.option.other.late",
            ],
          },
          "body": "सबसे करीबी तरीका: {total}। सुरक्षित है, पर {deadline} के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.reason.cushion-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cushion",
            ],
          },
          "body": "it would take you {by} under your cushion on {date}.",
        },
        {
          "id": "t-tmpl.afford.reason.cushion-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cushion",
            ],
          },
          "body": "{date} ko aap cushion se {by} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.reason.cushion-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cushion",
            ],
          },
          "body": "{date} को आप कुशन से {by} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.reason.deadline-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.deadline",
            ],
          },
          "body": "it misses your deadline.",
        },
        {
          "id": "t-tmpl.afford.reason.deadline-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.deadline",
            ],
          },
          "body": "yeh aapki tareekh ke baad hoga.",
        },
        {
          "id": "t-tmpl.afford.reason.deadline-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.deadline",
            ],
          },
          "body": "यह आपकी तारीख़ के बाद होगा।",
        },
        {
          "id": "t-tmpl.afford.reason.method_not_accepted-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.method_not_accepted",
            ],
          },
          "body": "you said you don't want to pay that way.",
        },
        {
          "id": "t-tmpl.afford.reason.method_not_accepted-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.method_not_accepted",
            ],
          },
          "body": "aapne kaha tha ki is tarah nahi dena.",
        },
        {
          "id": "t-tmpl.afford.reason.method_not_accepted-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.method_not_accepted",
            ],
          },
          "body": "आपने कहा था कि इस तरह नहीं देना।",
        },
        {
          "id": "t-tmpl.afford.reason.partial_not_allowed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.partial_not_allowed",
            ],
          },
          "body": "stores don't usually allow part payment for this.",
        },
        {
          "id": "t-tmpl.afford.reason.partial_not_allowed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.partial_not_allowed",
            ],
          },
          "body": "iske liye dukaan aam taur par thoda-thoda payment nahi leti.",
        },
        {
          "id": "t-tmpl.afford.reason.partial_not_allowed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.partial_not_allowed",
            ],
          },
          "body": "इसके लिए दुकानें आम तौर पर थोड़ा-थोड़ा भुगतान नहीं लेतीं।",
        },
        {
          "id": "t-tmpl.afford.reason.debt_load-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.debt_load",
            ],
          },
          "body": "your monthly loan payments would reach {load}% of salary (limit {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.debt_load-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.debt_load",
            ],
          },
          "body": "mahine ki kisht salary ka {load}% ho jaayegi (seema {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.debt_load-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.debt_load",
            ],
          },
          "body": "महीने की किस्तें सैलरी का {load}% हो जाएँगी (सीमा {limit}%)।",
        },
        {
          "id": "t-tmpl.afford.reason.costly-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.costly",
            ],
          },
          "body": "it costs {extra} extra; I'd look for one under {ceiling} extra.",
        },
        {
          "id": "t-tmpl.afford.reason.costly-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.costly",
            ],
          },
          "body": "isme {extra} extra lagta hai; {ceiling} se kam extra wala dhoondhiye.",
        },
        {
          "id": "t-tmpl.afford.reason.costly-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.costly",
            ],
          },
          "body": "इसमें {extra} अतिरिक्त लगता है; {ceiling} से कम अतिरिक्त वाला ढूँढिए।",
        },
        {
          "id": "t-tmpl.afford.reason.rate-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.rate",
            ],
          },
          "body": "the yearly rate works out to {rate}% (limit {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.rate-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.rate",
            ],
          },
          "body": "saalana dar {rate}% banti hai (seema {limit}%).",
        },
        {
          "id": "t-tmpl.afford.reason.rate-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.rate",
            ],
          },
          "body": "सालाना दर {rate}% बनती है (सीमा {limit}%)।",
        },
        {
          "id": "t-tmpl.afford.reason.tenure-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.tenure",
            ],
          },
          "body": "{months} months is longer than makes sense for this item (up to {max}).",
        },
        {
          "id": "t-tmpl.afford.reason.tenure-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.tenure",
            ],
          },
          "body": "{months} mahine is cheez ke liye zyada hain (zyada se zyada {max}).",
        },
        {
          "id": "t-tmpl.afford.reason.tenure-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.tenure",
            ],
          },
          "body": "{months} महीने इस चीज़ के लिए ज़्यादा हैं (ज़्यादा से ज़्यादा {max})।",
        },
        {
          "id": "t-tmpl.afford.reason.waiting_cheaper-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.waiting_cheaper",
            ],
          },
          "body": "waiting until {date} saves {saves}.",
        },
        {
          "id": "t-tmpl.afford.reason.waiting_cheaper-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.waiting_cheaper",
            ],
          },
          "body": "{date} tak rukne se {saves} bachta hai.",
        },
        {
          "id": "t-tmpl.afford.reason.waiting_cheaper-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.waiting_cheaper",
            ],
          },
          "body": "{date} तक रुकने से {saves} बचता है।",
        },
        {
          "id": "t-tmpl.afford.reason.cut_not_allowed-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cut_not_allowed",
            ],
          },
          "body": "those cuts would take a category below what you've already spent.",
        },
        {
          "id": "t-tmpl.afford.reason.cut_not_allowed-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cut_not_allowed",
            ],
          },
          "body": "yeh katautiyan ek category ko pehle se kharch kiye hue se neeche le jaayengi.",
        },
        {
          "id": "t-tmpl.afford.reason.cut_not_allowed-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.cut_not_allowed",
            ],
          },
          "body": "ये कटौतियाँ एक कैटेगरी को पहले से किए खर्च से नीचे ले जाएँगी।",
        },
        {
          "id": "t-tmpl.afford.reason.card_revolving-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.reason.card_revolving",
            ],
          },
          "body": "a card balance carried over costs more than it saves.",
        },
        {
          "id": "t-tmpl.afford.reason.card_revolving-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.reason.card_revolving",
            ],
          },
          "body": "card ka baaki balance aage badhane se bachat se zyada kharch hota hai.",
        },
        {
          "id": "t-tmpl.afford.reason.card_revolving-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.reason.card_revolving",
            ],
          },
          "body": "कार्ड का बाकी बैलेंस आगे बढ़ाने से बचत से ज़्यादा खर्च होता है।",
        },
        {
          "id": "t-tmpl.afford.risk.late_salary-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.late_salary",
            ],
          },
          "body": "One risk: if your salary comes {days} days late, you'd go {short} under your cushion.",
        },
        {
          "id": "t-tmpl.afford.risk.late_salary-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.late_salary",
            ],
          },
          "body": "Ek jokhim: agar salary {days} din der se aayi, to aap cushion se {short} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.risk.late_salary-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.late_salary",
            ],
          },
          "body": "एक जोखिम: अगर सैलरी {days} दिन देर से आई, तो आप कुशन से {short} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.risk.essentials_up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.essentials_up",
            ],
          },
          "body": "One risk: if essentials cost 10% more, you'd go {short} under your cushion.",
        },
        {
          "id": "t-tmpl.afford.risk.essentials_up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.essentials_up",
            ],
          },
          "body": "Ek jokhim: agar zaroori kharch 10% badh gaye, to aap cushion se {short} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.risk.essentials_up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.essentials_up",
            ],
          },
          "body": "एक जोखिम: अगर ज़रूरी खर्च 10% बढ़ गए, तो आप कुशन से {short} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.risk.rate_up-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_up",
            ],
          },
          "body": "One risk: if the loan rate rises by 1%, you'd go {short} under your cushion.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_up-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_up",
            ],
          },
          "body": "Ek jokhim: agar loan ki dar 1% badh gayi, to aap cushion se {short} neeche chale jaayenge.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_up-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_up",
            ],
          },
          "body": "एक जोखिम: अगर लोन की दर 1% बढ़ गई, तो आप कुशन से {short} नीचे चले जाएँगे।",
        },
        {
          "id": "t-tmpl.afford.risk.not_no_cost-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.not_no_cost",
            ],
          },
          "body": "It's called no-cost, but you'd still pay {extra} more than the price.",
        },
        {
          "id": "t-tmpl.afford.risk.not_no_cost-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.not_no_cost",
            ],
          },
          "body": "Ise no-cost kehte hain, par aap daam se {extra} zyada denge.",
        },
        {
          "id": "t-tmpl.afford.risk.not_no_cost-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.not_no_cost",
            ],
          },
          "body": "इसे नो-कॉस्ट कहते हैं, पर आप दाम से {extra} ज़्यादा देंगे।",
        },
        {
          "id": "t-tmpl.afford.risk.rate_high-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_high",
            ],
          },
          "body": "The yearly rate works out to about {rate}%, which is high.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_high-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_high",
            ],
          },
          "body": "Saalana dar lagbhag {rate}% banti hai, jo zyada hai.",
        },
        {
          "id": "t-tmpl.afford.risk.rate_high-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.rate_high",
            ],
          },
          "body": "सालाना दर लगभग {rate}% बनती है, जो ज़्यादा है।",
        },
        {
          "id": "t-tmpl.afford.risk.mismatch-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.mismatch",
            ],
          },
          "body": "The monthly amount and the rate you gave don't match; I used the higher total.",
        },
        {
          "id": "t-tmpl.afford.risk.mismatch-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.mismatch",
            ],
          },
          "body": "Aapki di hui mahine ki kisht aur dar mel nahi khaate; maine zyada kul rakam li hai.",
        },
        {
          "id": "t-tmpl.afford.risk.mismatch-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.mismatch",
            ],
          },
          "body": "आपकी दी हुई मासिक किस्त और दर मेल नहीं खातीं; मैंने ज़्यादा कुल रकम ली है।",
        },
        {
          "id": "t-tmpl.afford.risk.waiting_saves-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.waiting_saves",
            ],
          },
          "body": "Waiting until {date} would save {saves}.",
        },
        {
          "id": "t-tmpl.afford.risk.waiting_saves-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.waiting_saves",
            ],
          },
          "body": "{date} tak rukne se {saves} bachega.",
        },
        {
          "id": "t-tmpl.afford.risk.waiting_saves-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.waiting_saves",
            ],
          },
          "body": "{date} तक रुकने से {saves} बचेगा।",
        },
        {
          "id": "t-tmpl.afford.risk.offer_rejected-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.risk.offer_rejected",
            ],
          },
          "body": "I set one offer aside: {reason}",
        },
        {
          "id": "t-tmpl.afford.risk.offer_rejected-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.risk.offer_rejected",
            ],
          },
          "body": "Maine ek offer alag rakha: {reason}",
        },
        {
          "id": "t-tmpl.afford.risk.offer_rejected-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.risk.offer_rejected",
            ],
          },
          "body": "मैंने एक ऑफ़र अलग रखा: {reason}",
        },
        {
          "id": "t-tmpl.afford.change.more_today-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.more_today",
            ],
          },
          "body": "{gap} more today would let you pay in full.",
        },
        {
          "id": "t-tmpl.afford.change.more_today-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.more_today",
            ],
          },
          "body": "Aaj {gap} aur hote to poora de sakte the.",
        },
        {
          "id": "t-tmpl.afford.change.more_today-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.more_today",
            ],
          },
          "body": "आज {gap} और होते तो पूरा दे सकते थे।",
        },
        {
          "id": "t-tmpl.afford.change.wait-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.wait",
            ],
          },
          "body": "Waiting until {date} lets you pay in full.",
        },
        {
          "id": "t-tmpl.afford.change.wait-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.wait",
            ],
          },
          "body": "{date} tak rukne par poora de sakte hain.",
        },
        {
          "id": "t-tmpl.afford.change.wait-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.wait",
            ],
          },
          "body": "{date} तक रुकने पर पूरा दे सकते हैं।",
        },
        {
          "id": "t-tmpl.afford.change.first_emi-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.first_emi",
            ],
          },
          "body": "A first EMI on or after {date} removes the late-salary risk.",
        },
        {
          "id": "t-tmpl.afford.change.first_emi-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.first_emi",
            ],
          },
          "body": "Pehli EMI {date} ya uske baad ho to salary der se aane ka jokhim nahi rehta.",
        },
        {
          "id": "t-tmpl.afford.change.first_emi-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.first_emi",
            ],
          },
          "body": "पहली ईएमआई {date} या उसके बाद हो तो सैलरी देर से आने का जोखिम नहीं रहता।",
        },
        {
          "id": "t-tmpl.afford.change.keep_aside-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.keep_aside",
            ],
          },
          "body": "Or keep {amount} aside.",
        },
        {
          "id": "t-tmpl.afford.change.keep_aside-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.keep_aside",
            ],
          },
          "body": "Ya {amount} alag rakh lijiye.",
        },
        {
          "id": "t-tmpl.afford.change.keep_aside-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.keep_aside",
            ],
          },
          "body": "या {amount} अलग रख लीजिए।",
        },
        {
          "id": "t-tmpl.afford.change.habit-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.change.habit",
            ],
          },
          "body": "{name} averages {average} a month; {cut} less for {months} {months|month|months} covers the extra cost.",
        },
        {
          "id": "t-tmpl.afford.change.habit-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.change.habit",
            ],
          },
          "body": "{name} par mahine ka ausat {average} hai; {months} mahine tak {cut} kam karne se extra kharch nikal jaata hai.",
        },
        {
          "id": "t-tmpl.afford.change.habit-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.change.habit",
            ],
          },
          "body": "{name} पर महीने का औसत {average} है; {months} महीने तक {cut} कम करने से अतिरिक्त खर्च निकल जाता है।",
        },
        {
          "id": "t-tmpl.afford.chip.wait-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.wait",
            ],
          },
          "body": "What if I wait till {date}?",
        },
        {
          "id": "t-tmpl.afford.chip.wait-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.wait",
            ],
          },
          "body": "Agar main {date} tak ruku to?",
        },
        {
          "id": "t-tmpl.afford.chip.wait-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.wait",
            ],
          },
          "body": "अगर मैं {date} तक रुकूँ तो?",
        },
        {
          "id": "t-tmpl.afford.chip.took_emi-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.took_emi",
            ],
          },
          "body": "I took the EMI",
        },
        {
          "id": "t-tmpl.afford.chip.took_emi-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.took_emi",
            ],
          },
          "body": "Maine EMI le li",
        },
        {
          "id": "t-tmpl.afford.chip.took_emi-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.took_emi",
            ],
          },
          "body": "मैंने ईएमआई ले ली",
        },
        {
          "id": "t-tmpl.afford.chip.add_date-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.add_date",
            ],
          },
          "body": "Add rent's date",
        },
        {
          "id": "t-tmpl.afford.chip.add_date-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.add_date",
            ],
          },
          "body": "Rent ki tareekh jodiye",
        },
        {
          "id": "t-tmpl.afford.chip.add_date-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.add_date",
            ],
          },
          "body": "किराए की तारीख़ जोड़िए",
        },
        {
          "id": "t-tmpl.afford.confidence.a-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.a",
            ],
          },
          "body": "Confidence A: your figures are up to date.",
        },
        {
          "id": "t-tmpl.afford.confidence.a-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.a",
            ],
          },
          "body": "Bharosa A: aapke figures taaza hain.",
        },
        {
          "id": "t-tmpl.afford.confidence.a-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.a",
            ],
          },
          "body": "भरोसा A: आपके आँकड़े ताज़ा हैं।",
        },
        {
          "id": "t-tmpl.afford.confidence.b-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.b",
            ],
          },
          "body": "Confidence B:",
        },
        {
          "id": "t-tmpl.afford.confidence.b-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.b",
            ],
          },
          "body": "Bharosa B:",
        },
        {
          "id": "t-tmpl.afford.confidence.b-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.b",
            ],
          },
          "body": "भरोसा B:",
        },
        {
          "id": "t-tmpl.afford.confidence.c-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.c",
            ],
          },
          "body": "Confidence C:",
        },
        {
          "id": "t-tmpl.afford.confidence.c-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.c",
            ],
          },
          "body": "Bharosa C:",
        },
        {
          "id": "t-tmpl.afford.confidence.c-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.c",
            ],
          },
          "body": "भरोसा C:",
        },
        {
          "id": "t-tmpl.afford.confidence.d-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.d",
            ],
          },
          "body": "Confidence D: I'm missing something I need.",
        },
        {
          "id": "t-tmpl.afford.confidence.d-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.d",
            ],
          },
          "body": "Bharosa D: mujhe kuch zaroori jaankari chahiye.",
        },
        {
          "id": "t-tmpl.afford.confidence.d-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.confidence.d",
            ],
          },
          "body": "भरोसा D: मुझे कुछ ज़रूरी जानकारी चाहिए।",
        },
        {
          "id": "t-tmpl.afford.assumption.default_cushion-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_cushion",
            ],
          },
          "body": "No cushion is saved, so I assumed one month of fixed and essential costs.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_cushion-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_cushion",
            ],
          },
          "body": "Koi cushion saved nahi hai, isliye maine ek mahine ke pakke aur zaroori kharch maane.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_cushion-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_cushion",
            ],
          },
          "body": "कोई कुशन सेव नहीं है, इसलिए मैंने एक महीने के तय और ज़रूरी खर्च माने।",
        },
        {
          "id": "t-tmpl.afford.assumption.undated_commitment-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.undated_commitment",
            ],
          },
          "body": "A fixed payment has no date, so I assumed it's paid on salary day.",
        },
        {
          "id": "t-tmpl.afford.assumption.undated_commitment-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.undated_commitment",
            ],
          },
          "body": "Ek pakke bhugtaan ki tareekh nahi hai, isliye maine salary wale din maana.",
        },
        {
          "id": "t-tmpl.afford.assumption.undated_commitment-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.undated_commitment",
            ],
          },
          "body": "एक तय भुगतान की तारीख़ नहीं है, इसलिए मैंने सैलरी वाले दिन माना।",
        },
        {
          "id": "t-tmpl.afford.assumption.capture_residual-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.capture_residual",
            ],
          },
          "body": "Some spending isn't logged, so I added an allowance for it.",
        },
        {
          "id": "t-tmpl.afford.assumption.capture_residual-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.capture_residual",
            ],
          },
          "body": "Kuch kharch darj nahi hai, isliye uska andaaza jod diya.",
        },
        {
          "id": "t-tmpl.afford.assumption.capture_residual-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.capture_residual",
            ],
          },
          "body": "कुछ खर्च दर्ज नहीं है, इसलिए उसका अंदाज़ा जोड़ दिया।",
        },
        {
          "id": "t-tmpl.afford.assumption.stale_balance-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.stale_balance",
            ],
          },
          "body": "Your balance wasn't confirmed recently.",
        },
        {
          "id": "t-tmpl.afford.assumption.stale_balance-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.stale_balance",
            ],
          },
          "body": "Aapka balance haal mein confirm nahi hua.",
        },
        {
          "id": "t-tmpl.afford.assumption.stale_balance-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.stale_balance",
            ],
          },
          "body": "आपका बैलेंस हाल में कन्फ़र्म नहीं हुआ।",
        },
        {
          "id": "t-tmpl.afford.assumption.no_income-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_income",
            ],
          },
          "body": "I don't know your income yet.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_income-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_income",
            ],
          },
          "body": "Mujhe abhi aapki aamdani nahi pata.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_income-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_income",
            ],
          },
          "body": "मुझे अभी आपकी आमदनी नहीं पता।",
        },
        {
          "id": "t-tmpl.afford.assumption.no_budget_or_history-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_budget_or_history",
            ],
          },
          "body": "There's no budget or history to base this on.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_budget_or_history-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_budget_or_history",
            ],
          },
          "body": "Iske liye na budget hai na purana record.",
        },
        {
          "id": "t-tmpl.afford.assumption.no_budget_or_history-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.no_budget_or_history",
            ],
          },
          "body": "इसके लिए न बजट है न पुराना रिकॉर्ड।",
        },
        {
          "id": "t-tmpl.afford.assumption.thin_history-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.thin_history",
            ],
          },
          "body": "There's little history so far.",
        },
        {
          "id": "t-tmpl.afford.assumption.thin_history-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.thin_history",
            ],
          },
          "body": "Abhi tak record kam hai.",
        },
        {
          "id": "t-tmpl.afford.assumption.thin_history-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.thin_history",
            ],
          },
          "body": "अभी तक रिकॉर्ड कम है।",
        },
        {
          "id": "t-tmpl.afford.assumption.salary_not_received-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.salary_not_received",
            ],
          },
          "body": "This month's salary hasn't arrived yet; I counted on it.",
        },
        {
          "id": "t-tmpl.afford.assumption.salary_not_received-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.salary_not_received",
            ],
          },
          "body": "Is mahine ki salary abhi nahi aayi; maine use gina hai.",
        },
        {
          "id": "t-tmpl.afford.assumption.salary_not_received-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.salary_not_received",
            ],
          },
          "body": "इस महीने की सैलरी अभी नहीं आई; मैंने उसे गिना है।",
        },
        {
          "id": "t-tmpl.afford.assumption.debt_no_date-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.debt_no_date",
            ],
          },
          "body": "A loan has no payment date.",
        },
        {
          "id": "t-tmpl.afford.assumption.debt_no_date-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.debt_no_date",
            ],
          },
          "body": "Ek loan ki bhugtaan tareekh nahi hai.",
        },
        {
          "id": "t-tmpl.afford.assumption.debt_no_date-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.debt_no_date",
            ],
          },
          "body": "एक लोन की भुगतान तारीख़ नहीं है।",
        },
        {
          "id": "t-tmpl.afford.assumption.card_no_due_day-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.card_no_due_day",
            ],
          },
          "body": "A card has no due date, so I assumed the earliest.",
        },
        {
          "id": "t-tmpl.afford.assumption.card_no_due_day-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.card_no_due_day",
            ],
          },
          "body": "Ek card ki due date nahi hai, isliye sabse jaldi wali maani.",
        },
        {
          "id": "t-tmpl.afford.assumption.card_no_due_day-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.card_no_due_day",
            ],
          },
          "body": "एक कार्ड की ड्यू डेट नहीं है, इसलिए सबसे जल्दी वाली मानी।",
        },
        {
          "id": "t-tmpl.afford.assumption.default_fee-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_fee",
            ],
          },
          "body": "The offer doesn't state a processing fee, so I added a usual one.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_fee-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_fee",
            ],
          },
          "body": "Offer mein processing fee nahi likhi, isliye aam fee jod di.",
        },
        {
          "id": "t-tmpl.afford.assumption.default_fee-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.default_fee",
            ],
          },
          "body": "ऑफ़र में प्रोसेसिंग फ़ीस नहीं लिखी, इसलिए आम फ़ीस जोड़ दी।",
        },
        {
          "id": "t-tmpl.afford.assumption.assumed_card_rate-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.assumed_card_rate",
            ],
          },
          "body": "I assumed a usual card rate for the no-cost EMI.",
        },
        {
          "id": "t-tmpl.afford.assumption.assumed_card_rate-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.assumed_card_rate",
            ],
          },
          "body": "No-cost EMI ke liye maine card ki aam dar maani.",
        },
        {
          "id": "t-tmpl.afford.assumption.assumed_card_rate-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.assumed_card_rate",
            ],
          },
          "body": "नो-कॉस्ट ईएमआई के लिए मैंने कार्ड की आम दर मानी।",
        },
        {
          "id": "t-tmpl.afford.assumption.range_upper_bound-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.range_upper_bound",
            ],
          },
          "body": "You gave a range, so I used the higher end.",
        },
        {
          "id": "t-tmpl.afford.assumption.range_upper_bound-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.range_upper_bound",
            ],
          },
          "body": "Aapne range di thi, isliye maine upar wala sira liya.",
        },
        {
          "id": "t-tmpl.afford.assumption.range_upper_bound-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.range_upper_bound",
            ],
          },
          "body": "आपने रेंज दी थी, इसलिए मैंने ऊपर वाला सिरा लिया।",
        },
        {
          "id": "t-tmpl.afford.assumption.deadline_in_past-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.deadline_in_past",
            ],
          },
          "body": "That date has passed, so I used today.",
        },
        {
          "id": "t-tmpl.afford.assumption.deadline_in_past-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.deadline_in_past",
            ],
          },
          "body": "Woh tareekh nikal chuki hai, isliye aaj ki li.",
        },
        {
          "id": "t-tmpl.afford.assumption.deadline_in_past-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.deadline_in_past",
            ],
          },
          "body": "वह तारीख़ निकल चुकी है, इसलिए आज की ली।",
        },
        {
          "id": "t-tmpl.afford.assumption.approximate_amount-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.approximate_amount",
            ],
          },
          "body": "The amount was approximate.",
        },
        {
          "id": "t-tmpl.afford.assumption.approximate_amount-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.approximate_amount",
            ],
          },
          "body": "Rakam andaaze ki thi.",
        },
        {
          "id": "t-tmpl.afford.assumption.approximate_amount-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.approximate_amount",
            ],
          },
          "body": "रकम अंदाज़े की थी।",
        },
        {
          "id": "t-tmpl.afford.assumption.not_asked-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.not_asked",
            ],
          },
          "body": "I couldn't confirm one fact, so I used the safer value.",
        },
        {
          "id": "t-tmpl.afford.assumption.not_asked-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.not_asked",
            ],
          },
          "body": "Ek baat confirm nahi ho saki, isliye surakshit wala maan liya.",
        },
        {
          "id": "t-tmpl.afford.assumption.not_asked-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.assumption.not_asked",
            ],
          },
          "body": "एक बात कन्फ़र्म नहीं हो सकी, इसलिए सुरक्षित वाला मान लिया।",
        },
        {
          "id": "t-tmpl.afford.distress-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.distress",
            ],
          },
          "body":
            "That sounds heavy, and I won't give a buy-or-wait verdict on it. If it helps, I can show what is due and what can move. Talking to someone you trust, or a local helpline, can help too.",
        },
        {
          "id": "t-tmpl.afford.distress-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.distress",
            ],
          },
          "body":
            "Yeh bhaari lag raha hai, aur is par main kharidne ya rukne ka faisla nahi dunga. Chahein to main dikha sakta hoon ki kya dena hai aur kya aage ho sakta hai. Kisi apne se baat karna ya local helpline bhi madad kar sakti hai.",
        },
        {
          "id": "t-tmpl.afford.distress-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.distress",
            ],
          },
          "body":
            "यह भारी लग रहा है, और इस पर मैं खरीदने या रुकने का फ़ैसला नहीं दूँगा। चाहें तो मैं दिखा सकता हूँ कि क्या देना है और क्या आगे हो सकता है। किसी अपने से बात करना या लोकल हेल्पलाइन भी मदद कर सकती है।",
        },
        {
          "id": "t-tmpl.afford.security-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.security",
            ],
          },
          "body": "I can't say which one to buy. I can check whether a monthly amount fits your budget, if you tell me how much.",
        },
        {
          "id": "t-tmpl.afford.security-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.security",
            ],
          },
          "body":
            "Main yeh nahi bata sakta ki kaunsa lena hai. Aap rakam batayein to main dekh sakta hoon ki mahine ki itni rakam budget mein aati hai ya nahi.",
        },
        {
          "id": "t-tmpl.afford.security-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.security",
            ],
          },
          "body": "मैं यह नहीं बता सकता कि कौन-सा लेना है। आप रकम बताएँ तो मैं देख सकता हूँ कि महीने की इतनी रकम बजट में आती है या नहीं।",
        },
        {
          "id": "t-tmpl.afford.chip.contribution-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford.chip.contribution",
            ],
          },
          "body": "Check {amount} a month",
        },
        {
          "id": "t-tmpl.afford.chip.contribution-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford.chip.contribution",
            ],
          },
          "body": "Mahine ke {amount} check karo",
        },
        {
          "id": "t-tmpl.afford.chip.contribution-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford.chip.contribution",
            ],
          },
          "body": "महीने के {amount} देखें",
        },
        {
          "id": "t-tmpl.afford-en",
          "type": "template",
          "lang": "en",
          "tags": {
            "situation": [
              "tmpl.afford",
            ],
          },
          "body": "I couldn't work this out just now. Try again in a moment.",
        },
        {
          "id": "t-tmpl.afford-hinglish",
          "type": "template",
          "lang": "hinglish",
          "tags": {
            "situation": [
              "tmpl.afford",
            ],
          },
          "body": "Abhi yeh nahi ho paaya. Thodi der mein dobara try kijiye.",
        },
        {
          "id": "t-tmpl.afford-hi",
          "type": "template",
          "lang": "hi",
          "tags": {
            "situation": [
              "tmpl.afford",
            ],
          },
          "body": "अभी यह नहीं हो पाया। थोड़ी देर में दोबारा कोशिश कीजिए।",
        },
      ],
    },
  },
};
